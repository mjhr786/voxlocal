package app.voxlocal.domain.session

import app.voxlocal.domain.text.PolishMode

/** Pure transitions. The coordinator performs the effects. */
object SessionReducer {
    fun reduce(state: SessionState, event: SessionEvent): SessionStep = when (event) {
        is StartRequested -> start(state, event)
        is MicReady -> only<Starting>(state) {
            keep(
                Recording(
                    origin = it.origin,
                    sessionId = it.sessionId,
                    capSeconds = it.capSeconds,
                    modelId = it.modelId,
                    startedAtElapsedMs = event.startedAtElapsedMs,
                ),
            )
        }
        StartFailed -> only<Starting>(state) {
            failed(FailReason.AudioInit, ReleaseMic, DiscardAudio)
        }
        CancelRequested -> cancel(state)
        StopRequested -> only<Recording>(state) {
            stopping(it, CloseReason.UserStop)
        }
        CapReached -> only<Recording>(state) {
            stopping(it, CloseReason.Cap)
        }
        FocusLost -> only<Recording>(state) {
            stopping(it, CloseReason.FocusLost)
        }
        AudioInterrupted -> only<Recording>(state) {
            stopping(it, CloseReason.Interrupted)
        }
        AudioFailed -> when (state) {
            is Starting, is Recording -> failed(FailReason.AudioInit, ReleaseMic, DiscardAudio)
            else -> keep(state)
        }
        AudioOverrun -> only<Recording>(state) {
            failed(FailReason.AudioOverrun, ReleaseMic, DiscardAudio)
        }
        is CaptureClosed -> only<Stopping>(state) {
            close(it, event)
        }
        is TranscriptReady -> only<Transcribing>(state) {
            if (event.text.isBlank()) {
                failed(FailReason.Empty, DiscardAudio)
            } else {
                step(
                    Polishing(
                        origin = it.origin,
                        sessionId = it.sessionId,
                        modelId = it.modelId,
                        durationMs = it.durationMs,
                        closeReason = it.closeReason,
                        transcript = event.text,
                        language = event.language,
                        asrDurationMs = event.asrDurationMs,
                    ),
                    PolishTranscript(event.text, event.asrDurationMs),
                )
            }
        }
        is EngineFailed -> only<Transcribing>(state) {
            failed(FailReason.Engine, DiscardAudio)
        }
        is PolishReady -> only<Polishing>(state) {
            persist(
                it,
                event.deliveredText.ifBlank { it.transcript },
                event.mode,
                event.durationMs,
                event.polishModelId,
            )
        }
        is PolishFallback -> only<Polishing>(state) {
            val delivered = event.deliveredText.ifBlank { it.transcript }
            persist(it, delivered, PolishMode.Deterministic, event.durationMs, null)
        }
        is RowWritten -> only<Persisting>(state) {
            val outcome = initialOutcome(it.origin)
            step(
                Inserting(
                    origin = it.origin,
                    sessionId = it.sessionId,
                    entryId = event.entryId,
                    deliveredText = it.deliveredText,
                    outcome = outcome,
                    closeReason = it.closeReason,
                ),
                Insert(it.origin, it.deliveredText),
            )
        }
        RowWriteFailed -> only<Persisting>(state) {
            keep(
                Completed(
                    origin = it.origin,
                    deliveredText = it.deliveredText,
                    outcome = InsertionOutcome.CopyOffered,
                    closeReason = it.closeReason,
                ),
            )
        }
        DeliverySucceeded -> only<Inserting>(state) {
            keep(
                Completed(
                    origin = it.origin,
                    deliveredText = it.deliveredText,
                    outcome = successOutcome(it.origin),
                    closeReason = it.closeReason,
                ),
            )
        }
        DeliveryFailed -> only<Inserting>(state) {
            keep(
                Completed(
                    origin = it.origin,
                    deliveredText = it.deliveredText,
                    outcome = InsertionOutcome.CopyOffered,
                    closeReason = it.closeReason,
                ),
            )
        }
        ImeReshowDeadlineElapsed -> if (state is Inserting) {
            keep(
                Completed(
                    origin = state.origin,
                    deliveredText = state.deliveredText,
                    outcome = InsertionOutcome.CopyOffered,
                    closeReason = state.closeReason,
                ),
            )
        } else {
            keep(state)
        }
    }

    private fun start(state: SessionState, event: StartRequested): SessionStep {
        if (state !is Idle && !state.terminal) return keep(state)
        if (!event.permissionGranted) return failed(FailReason.NoPermission, OpenPermissionScreen)
        if (event.secretField) return failed(FailReason.SecretField)
        if (!event.gateFree) return failed(FailReason.Busy)
        if (!event.modelResident) return failed(FailReason.NotLoaded, ShowFailure(FailReason.NotLoaded))
        return step(
            Starting(
                origin = event.origin,
                sessionId = event.sessionId,
                capSeconds = event.capSeconds,
                modelId = event.modelId,
            ),
            StartForegroundMic(event.sessionId, event.capSeconds),
        )
    }

    private fun cancel(state: SessionState): SessionStep = when (state) {
        is Starting, is Recording, is Stopping -> step(Cancelled, ReleaseMic, DiscardAudio)
        is Transcribing -> step(Cancelled, DropResultWhenReady, DiscardAudio)
        is Polishing -> step(Cancelled, DropResultWhenReady)
        else -> keep(state)
    }

    private fun stopping(state: Recording, reason: CloseReason): SessionStep = step(
        Stopping(
            origin = state.origin,
            sessionId = state.sessionId,
            capSeconds = state.capSeconds,
            modelId = state.modelId,
            startedAtElapsedMs = state.startedAtElapsedMs,
            closeReason = reason,
        ),
        CloseCapture(reason),
    )

    private fun close(state: Stopping, event: CaptureClosed): SessionStep {
        if (event.durationMs < MIN_TRANSCRIBE_DURATION_MS) {
            val reason = if (event.reason == CloseReason.FocusLost || event.reason == CloseReason.Interrupted) {
                FailReason.Interrupted
            } else {
                FailReason.NoSpeech
            }
            return failed(reason, DiscardAudio)
        }
        return step(
            Transcribing(
                origin = state.origin,
                sessionId = state.sessionId,
                modelId = state.modelId,
                durationMs = event.durationMs,
                closeReason = event.reason,
            ),
            ResampleAndInfer,
        )
    }

    private fun persist(
        state: Polishing,
        deliveredText: String,
        mode: PolishMode,
        polishDurationMs: Long,
        polishModelId: String?,
    ): SessionStep {
        val draft = HistoryDraft(
            transcript = state.transcript,
            deliveredText = deliveredText,
            polishMode = mode,
            modelId = state.modelId,
            durationMs = state.durationMs,
            asrDurationMs = state.asrDurationMs,
            polishDurationMs = polishDurationMs,
            language = state.language,
            origin = state.origin,
            outcome = initialOutcome(state.origin),
            polishModelId = if (mode == PolishMode.OnDeviceLlm) polishModelId else null,
        )
        return step(
            Persisting(
                origin = state.origin,
                sessionId = state.sessionId,
                modelId = state.modelId,
                durationMs = state.durationMs,
                closeReason = state.closeReason,
                transcript = state.transcript,
                language = state.language,
                asrDurationMs = state.asrDurationMs,
                deliveredText = deliveredText,
                polishMode = mode,
                polishDurationMs = polishDurationMs,
            ),
            Persist(draft),
        )
    }

    private inline fun <reified T : SessionState> only(
        state: SessionState,
        block: (T) -> SessionStep,
    ): SessionStep = if (state is T) block(state) else keep(state)

    private fun keep(state: SessionState): SessionStep = SessionStep(state, emptyList())

    private fun step(state: SessionState, vararg effects: SessionEffect): SessionStep =
        SessionStep(state, effects.toList())

    private fun failed(reason: FailReason, vararg effects: SessionEffect): SessionStep =
        SessionStep(Failed(reason), effects.toList())
}
