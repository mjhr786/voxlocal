package app.voxlocal.domain.session

import app.voxlocal.domain.engine.EngineError
import app.voxlocal.domain.text.PolishMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionReducerTest {
    @Test
    fun missingPermissionDoesNotStartTheMicrophone() {
        val step = SessionReducer.reduce(Idle, start(permissionGranted = false))
        assertEquals(FailReason.NoPermission, (step.state as Failed).reason)
        assertTrue(step.effects.contains(OpenPermissionScreen))
        assertFalse(step.effects.any { it is StartForegroundMic })
    }

    @Test
    fun aSecretFieldDoesNotStartTheMicrophone() {
        val step = SessionReducer.reduce(Idle, start(secretField = true))
        assertEquals(FailReason.SecretField, (step.state as Failed).reason)
        assertTrue(step.effects.isEmpty())
    }

    @Test
    fun aBusyGateDoesNotStartTheMicrophone() {
        val step = SessionReducer.reduce(Idle, start(gateFree = false))
        assertEquals(FailReason.Busy, (step.state as Failed).reason)
        assertTrue(step.effects.isEmpty())
    }

    @Test
    fun aMissingModelDoesNotStartTheMicrophone() {
        val step = SessionReducer.reduce(Idle, start(modelResident = false))
        assertEquals(FailReason.NotLoaded, (step.state as Failed).reason)
        assertTrue(step.effects.contains(ShowFailure(FailReason.NotLoaded)))
        assertFalse(step.effects.any { it is StartForegroundMic })
    }

    @Test
    fun aSecondStartWhileRecordingIsIgnored() {
        val step = SessionReducer.reduce(recording(), start())
        assertTrue(step.state is Recording)
        assertTrue(step.effects.isEmpty())
    }

    @Test
    fun aShortClipDoesNotInfer() {
        val stopping = SessionReducer.reduce(recording(), StopRequested).state
        val step = SessionReducer.reduce(stopping, CaptureClosed(249, CloseReason.UserStop))
        assertEquals(FailReason.NoSpeech, (step.state as Failed).reason)
        assertTrue((step.state as Failed).deliveredText.isEmpty())
        assertFalse(step.effects.any { it is ResampleAndInfer || it is Persist || it is Insert })
    }

    @Test
    fun theDurationFloorIsInclusive() {
        val stopping = SessionReducer.reduce(recording(), StopRequested).state
        val step = SessionReducer.reduce(stopping, CaptureClosed(MIN_TRANSCRIBE_DURATION_MS, CloseReason.UserStop))
        assertTrue(step.state is Transcribing)
        assertTrue(step.effects.contains(ResampleAndInfer))
    }

    @Test
    fun overrunDiscardsAndDoesNotInfer() {
        val step = SessionReducer.reduce(recording(), AudioOverrun)
        assertEquals(FailReason.AudioOverrun, (step.state as Failed).reason)
        assertTrue(step.effects.contains(DiscardAudio))
        assertFalse(step.effects.any { it is ResampleAndInfer || it is Persist })
    }

    @Test
    fun emptyAndFailedTranscriptsInventNothing() {
        val transcribing = transcribing()
        val empty = SessionReducer.reduce(transcribing, TranscriptReady("   ", "en", 12))
        assertEquals(FailReason.Empty, (empty.state as Failed).reason)
        assertTrue((empty.state as Failed).deliveredText.isEmpty())
        assertFalse(empty.effects.any { it is Persist || it is Insert })

        val failed = SessionReducer.reduce(transcribing, EngineFailed(EngineError.Native))
        assertEquals(FailReason.Engine, (failed.state as Failed).reason)
        assertTrue((failed.state as Failed).deliveredText.isEmpty())
        assertFalse(failed.effects.any { it is Persist || it is Insert })
    }

    @Test
    fun cancelDuringPolishingWritesNothing() {
        val step = SessionReducer.reduce(polishing(), CancelRequested)
        assertTrue(step.state is Cancelled)
        assertTrue(step.effects.contains(DropResultWhenReady))
        assertFalse(step.effects.any { it is Persist || it is Insert })
    }

    @Test
    fun polishFailureStillPersistsTheDeterministicText() {
        val step = SessionReducer.reduce(polishing(), PolishFallback("hello ", 4))
        val persisting = step.state as Persisting
        assertEquals("hello ", persisting.deliveredText)
        assertEquals(PolishMode.Deterministic, persisting.polishMode)
        val draft = step.effects.filterIsInstance<Persist>().single().draft
        assertEquals("hello", draft.transcript)
        assertEquals("hello ", draft.deliveredText)
        assertEquals(InsertionOutcome.NotRequested, draft.outcome)
    }

    @Test
    fun theFloatingButtonStartsAsCopyOfferedAndCommitsWhenTheFieldTakesTheText() {
        assertEquals(InsertionOutcome.CopyOffered, initialOutcome(SessionOrigin.Bubble))
        assertEquals(InsertionOutcome.Committed, successOutcome(SessionOrigin.Bubble))
    }

    @Test
    fun aFailedInsertKeepsThePersistedText() {
        val persisting = SessionReducer.reduce(polishing(), PolishFallback("hello ", 4)).state
        val inserted = SessionReducer.reduce(persisting, RowWritten("row-1"))
        assertTrue(inserted.effects.any { it is Insert })
        val completed = SessionReducer.reduce(inserted.state, DeliveryFailed).state as Completed
        assertEquals("hello ", completed.deliveredText)
        assertEquals(InsertionOutcome.CopyOffered, completed.outcome)
    }

    @Test
    fun aFailedHistoryWriteKeepsTheTextOnScreen() {
        val persisting = SessionReducer.reduce(polishing(), PolishFallback("hello ", 4)).state
        val completed = SessionReducer.reduce(persisting, RowWriteFailed).state as Completed
        assertEquals("hello ", completed.deliveredText)
        assertEquals(InsertionOutcome.CopyOffered, completed.outcome)
    }

    @Test
    fun theReshowDeadlineOnlyEndsInserting() {
        assertTrue(SessionReducer.reduce(Idle, ImeReshowDeadlineElapsed).state is Idle)
        val inserting = SessionReducer.reduce(
            SessionReducer.reduce(polishing(), PolishFallback("hello ", 1)).state,
            RowWritten("row-1"),
        ).state
        val completed = SessionReducer.reduce(inserting, ImeReshowDeadlineElapsed).state as Completed
        assertEquals(InsertionOutcome.CopyOffered, completed.outcome)
        assertEquals("hello ", completed.deliveredText)
    }

    @Test
    fun cancelFromRecordingDiscardsAudio() {
        val step = SessionReducer.reduce(recording(), CancelRequested)
        assertTrue(step.state is Cancelled)
        assertTrue(step.effects.contains(DiscardAudio))
        assertFalse(step.effects.any { it is ResampleAndInfer || it is Persist })
    }

    @Test
    fun focusLossStopsARecordingAndKeepsALongClip() {
        val step = SessionReducer.reduce(recording(), FocusLost)
        val stopping = step.state as Stopping
        assertEquals(CloseReason.FocusLost, stopping.closeReason)
        assertTrue(step.effects.contains(CloseCapture(CloseReason.FocusLost)))
        val closed = SessionReducer.reduce(stopping, CaptureClosed(1_000, CloseReason.FocusLost))
        val transcribing = closed.state as Transcribing
        assertEquals(CloseReason.FocusLost, transcribing.closeReason)
        assertTrue(closed.effects.contains(ResampleAndInfer))
    }

    @Test
    fun aShortFocusLossDoesNotInfer() {
        val stopping = SessionReducer.reduce(recording(), FocusLost).state
        val step = SessionReducer.reduce(stopping, CaptureClosed(249, CloseReason.FocusLost))
        assertEquals(FailReason.Interrupted, (step.state as Failed).reason)
        assertFalse(step.effects.any { it is ResampleAndInfer || it is Persist })
    }

    private fun start(
        permissionGranted: Boolean = true,
        secretField: Boolean = false,
        gateFree: Boolean = true,
        modelResident: Boolean = true,
    ) = StartRequested(
        origin = SessionOrigin.InApp,
        permissionGranted = permissionGranted,
        secretField = secretField,
        gateFree = gateFree,
        modelResident = modelResident,
        capSeconds = 60,
        sessionId = "session-1",
        modelId = "speech-1",
    )

    private fun recording(): Recording {
        val starting = SessionReducer.reduce(Idle, start()).state
        return SessionReducer.reduce(starting, MicReady(0)).state as Recording
    }

    private fun transcribing(): Transcribing {
        val stopping = SessionReducer.reduce(recording(), StopRequested).state
        return SessionReducer.reduce(stopping, CaptureClosed(1_000, CloseReason.UserStop)).state as Transcribing
    }

    private fun polishing(): Polishing =
        SessionReducer.reduce(transcribing(), TranscriptReady("hello", "en", 20)).state as Polishing
}
