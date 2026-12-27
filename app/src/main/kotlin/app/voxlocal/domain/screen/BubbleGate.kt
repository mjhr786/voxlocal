package app.voxlocal.domain.screen

/**
 * Whether the floating button may show or write.
 * A password field and this app's own screens stay closed.
 * An in-progress session keeps the stop and cancel controls up.
 */
data class FocusedField(
    val editable: Boolean,
    val password: Boolean,
    val ownApp: Boolean,
)

data class BubbleChrome(
    val recording: Boolean,
    val canStop: Boolean,
    val canCancel: Boolean,
)

fun bubbleMayInsert(field: FocusedField?): Boolean {
    if (field == null) return false
    return field.editable && !field.password && !field.ownApp
}

fun bubbleMayShow(field: FocusedField?, sessionLive: Boolean, keyguardLocked: Boolean): Boolean {
    if (keyguardLocked && !sessionLive) return false
    if (sessionLive) return true
    return bubbleMayInsert(field)
}

fun chromeFor(phase: HomePhase): BubbleChrome = when (phase) {
    HomePhase.Recording -> BubbleChrome(recording = true, canStop = true, canCancel = true)
    HomePhase.Starting,
    HomePhase.Stopping,
    HomePhase.Transcribing,
    HomePhase.Polishing,
    -> BubbleChrome(recording = true, canStop = false, canCancel = true)
    HomePhase.Persisting,
    HomePhase.Inserting,
    -> BubbleChrome(recording = true, canStop = false, canCancel = false)
    HomePhase.Idle,
    HomePhase.Completed,
    HomePhase.Cancelled,
    HomePhase.Failed,
    -> BubbleChrome(recording = false, canStop = false, canCancel = false)
}
