package app.voxlocal.domain.settings

import app.voxlocal.domain.audio.DurationCapPolicy

data class Settings(
    val onboardingComplete: Boolean,
    val trailingSpace: Boolean,
    val durationCapSeconds: Int,
    /** Cache of the Room active speech row. Absent is not a model. Room is the authority. */
    val activeModelId: String? = null,
    /** Cache of the Room active language-model row. Absent is not a model. Room is the authority. */
    val activePolishModelId: String? = null,
) {
    init {
        require(durationCapSeconds in DurationCapPolicy.MIN_SECONDS..DurationCapPolicy.ABSOLUTE_MAX_SECONDS) {
            "durationCapSeconds"
        }
    }

    companion object {
        val Default = Settings(
            onboardingComplete = false,
            trailingSpace = false,
            durationCapSeconds = DurationCapPolicy.DEFAULT_SECONDS,
        )
    }
}
