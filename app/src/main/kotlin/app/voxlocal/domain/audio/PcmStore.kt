package app.voxlocal.domain.audio

/** PCM for one capture. The path stays inside the implementation. History never stores it. */
interface PcmStore {
    fun create(sessionId: String)

    fun append(sessionId: String, pcm: ByteArray)

    fun read(sessionId: String): ByteArray

    fun delete(sessionId: String)

    fun sweep()
}
