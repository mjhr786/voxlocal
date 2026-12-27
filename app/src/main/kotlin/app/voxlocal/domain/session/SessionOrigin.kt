package app.voxlocal.domain.session

enum class SessionOrigin {
    InApp,
    RecognitionService,
    RecognizeSpeechActivity,
    VoiceIme,
    Bubble,
}

enum class InsertionOutcome {
    NotRequested,
    ReturnedToCaller,
    Committed,
    CopyOffered,
}

/** A floor so a tap that immediately loses focus does not call the model. Not a speech threshold. */
const val MIN_TRANSCRIBE_DURATION_MS = 250L

/** Stop-to-text budget. If speech has already used it, the language model is skipped. */
const val STOP_TO_TEXT_BUDGET_MS = 1_500L

/** Hang cap for language-model polish. Not a measured latency and not permission to spend it. */
const val POLISH_DEADLINE_MS = 2_000L

/** Wait for the input method to return after the panel finishes. Not a measured keyboard latency. */
const val IME_RESHOW_DEADLINE_MS = 3_000L

fun initialOutcome(origin: SessionOrigin): InsertionOutcome = when (origin) {
    SessionOrigin.InApp -> InsertionOutcome.NotRequested
    SessionOrigin.RecognitionService,
    SessionOrigin.RecognizeSpeechActivity,
    SessionOrigin.VoiceIme,
    SessionOrigin.Bubble,
    -> InsertionOutcome.CopyOffered
}

fun successOutcome(origin: SessionOrigin): InsertionOutcome = when (origin) {
    SessionOrigin.InApp -> InsertionOutcome.NotRequested
    SessionOrigin.VoiceIme,
    SessionOrigin.Bubble,
    -> InsertionOutcome.Committed
    SessionOrigin.RecognitionService,
    SessionOrigin.RecognizeSpeechActivity,
    -> InsertionOutcome.ReturnedToCaller
}
