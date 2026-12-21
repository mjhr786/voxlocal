package app.voxlocal

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchitectureBoundaryTest {
    @Test
    fun domainDoesNotImportAndroid() {
        val domain = sourceRoot().resolve("main/kotlin/app/voxlocal/domain")
        assertTrue(domain.isDirectory)
        kotlinFiles(domain).forEach { file ->
            file.readLines().forEach { line ->
                assertFalse(file.path + ": " + line, line.contains("android.") || line.contains("androidx."))
            }
        }
    }

    @Test
    fun uiDoesNotImportDataEngineOrSpeech() {
        val ui = sourceRoot().resolve("main/kotlin/app/voxlocal/ui")
        assertTrue(ui.isDirectory)
        kotlinFiles(ui).forEach { file ->
            file.readLines().forEach { line ->
                assertFalse(line, line.startsWith("import app.voxlocal.data"))
                assertFalse(line, line.startsWith("import app.voxlocal.engine"))
                assertFalse(line, line.startsWith("import app.voxlocal.speech"))
            }
        }
    }

    @Test
    fun dataDoesNotTouchTheMicrophone() {
        val data = sourceRoot().resolve("main/kotlin/app/voxlocal/data")
        assertTrue(data.isDirectory)
        kotlinFiles(data).forEach { file ->
            val text = file.readText()
            assertFalse(text.contains("RecorderService"))
            assertFalse(text.contains("AudioRecord"))
            assertFalse(text.contains("app.voxlocal.speech"))
        }
    }

    @Test
    fun userFacingSourcesDoNotNameHandy() {
        val bannedPhrases = listOf(
            "Handy",
            "cjpais",
            "Download model",
            "Start transcription",
            "Transcribe now",
            "Polish is on",
        )
        sourceRoot().resolve("main").walkTopDown()
            .filter { it.isFile && it.extension in setOf("kt", "xml") }
            .forEach { file ->
                val text = file.readText()
                bannedPhrases.forEach { phrase ->
                    assertFalse(file.path, text.contains(phrase))
                }
            }
    }

    private fun sourceRoot(): File {
        val candidates = listOf(File("src"), File("app/src"))
        return candidates.firstOrNull { it.isDirectory }
            ?: error("No app sources from ${File(".").absolutePath}")
    }

    private fun kotlinFiles(root: File): List<File> =
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
}
