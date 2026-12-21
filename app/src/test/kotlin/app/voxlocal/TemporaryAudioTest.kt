package app.voxlocal

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TemporaryAudioTest {
    @Test
    fun sweepDeletesFilesLeftInTheAudioCache() {
        val cache = Files.createTempDirectory("voxlocal-cache").toFile()
        val audio = File(cache, "audio")
        audio.mkdirs()
        val pcm = File(audio, "session.pcm")
        pcm.writeBytes(byteArrayOf(1, 2, 3))
        val nested = File(audio, "nested")
        nested.mkdirs()

        sweepTemporaryAudio(cache)

        assertFalse(pcm.exists())
        assertTrue(audio.exists())
        assertTrue(nested.exists())
    }

    @Test
    fun sweepIgnoresAMissingAudioDirectory() {
        val cache = Files.createTempDirectory("voxlocal-cache-empty").toFile()
        sweepTemporaryAudio(cache)
        assertFalse(File(cache, "audio").exists())
    }
}
