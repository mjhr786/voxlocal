package app.voxlocal.data.files

import app.voxlocal.domain.audio.PcmStore
import java.io.File

/** Capture PCM under cacheDir/audio. Backup does not include cache. */
class AudioCache(
    private val cacheDir: File,
) : PcmStore {
    override fun create(sessionId: String) {
        val file = file(sessionId)
        file.parentFile?.mkdirs()
        file.writeBytes(ByteArray(0))
    }

    override fun append(sessionId: String, pcm: ByteArray) {
        if (pcm.isEmpty()) return
        val file = file(sessionId)
        file.parentFile?.mkdirs()
        file.appendBytes(pcm)
    }

    override fun read(sessionId: String): ByteArray {
        val file = file(sessionId)
        if (!file.isFile) return ByteArray(0)
        return file.readBytes()
    }

    override fun delete(sessionId: String) {
        file(sessionId).delete()
    }

    override fun sweep() {
        val directory = File(cacheDir, DIRECTORY)
        if (!directory.isDirectory) return
        directory.listFiles()?.forEach { child ->
            if (child.isFile) child.delete()
        }
    }

    private fun file(sessionId: String): File {
        require(sessionId.isNotEmpty())
        require(sessionId.all { it.isLetterOrDigit() || it == '-' })
        return File(File(cacheDir, DIRECTORY), "$sessionId.pcm")
    }

    private companion object {
        const val DIRECTORY = "audio"
    }
}
