package app.voxlocal.domain.audio

/**
 * The recording cap stored in settings.
 *
 * [ABSOLUTE_MAX_SECONDS] stays 60 until a device test recorded in Docs/Status.md raises it.
 */
object DurationCapPolicy {
    const val MIN_SECONDS = 1
    const val ABSOLUTE_MAX_SECONDS = 60
    const val DEFAULT_SECONDS = ABSOLUTE_MAX_SECONDS

    fun clamp(seconds: Int): Int = seconds.coerceIn(MIN_SECONDS, ABSOLUTE_MAX_SECONDS)
}
