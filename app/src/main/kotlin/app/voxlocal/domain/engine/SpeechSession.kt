package app.voxlocal.domain.engine

import kotlinx.coroutines.flow.Flow

/**
 * One recording. Frames are accepted while the user is speaking.
 * The first build transcribes the whole buffer from [finish].
 */
interface SpeechSession {
    val partials: Flow<String>

    suspend fun accept(frame: PcmFrame)

    suspend fun finish(): TranscriptResult

    fun cancel()
}

class PcmFrame(
    val sampleRateHz: Int,
    val samples: ShortArray,
)

/**
 * [hint] is the unused dictionary hook. The UI does not pass it.
 * [trimNonSpeech] is accepted and ignored until voice-activity detection is measured.
 */
data class TranscribeOptions(
    val hint: String? = null,
    val trimNonSpeech: Boolean = false,
)
