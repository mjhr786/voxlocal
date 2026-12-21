package app.voxlocal

import java.io.File
import org.junit.Assert.assertEquals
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
    fun catalogDoesNotOpenTheNetworkOrBackUpHistory() {
        val main = sourceRoot().resolve("main")
        main.walkTopDown()
            .filter { it.isFile && it.extension in setOf("kt", "xml") }
            .forEach { file ->
                val text = file.readText()
                val folded = text.lowercase()
                assertFalse(file.path, folded.contains("okhttp"))
                assertFalse(file.path, folded.contains("httpurlconnection"))
                assertFalse(file.path, folded.contains("java.net.url"))
                assertFalse(file.path, folded.contains("workmanager"))
                assertFalse(file.path, folded.contains("fallbacktodestructivemigration"))
                assertFalse(file.path, text.contains("RECORD_AUDIO"))
                assertFalse(file.path, text.contains("android.permission.INTERNET"))
            }

        val backup = main.resolve("res/xml/backup_rules.xml").readText()
        val extraction = main.resolve("res/xml/data_extraction_rules.xml").readText()
        listOf("lvt.db", "lvt.db-wal", "lvt.db-shm", "models").forEach { name ->
            assertTrue(backup, backup.contains(name))
            assertTrue(extraction, extraction.contains(name))
        }
        assertTrue(extraction.contains("cloud-backup"))
        assertTrue(extraction.contains("device-transfer"))

        val manifest = main.resolve("AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:allowBackup=\"true\""))
        assertFalse(manifest.contains("allowBackup=\"false\""))
        assertTrue(manifest.contains("@xml/backup_rules"))
        assertTrue(manifest.contains("@xml/data_extraction_rules"))

        val database = main.resolve("kotlin/app/voxlocal/data/db/AppDatabase.kt").readText()
        assertTrue(database.contains("exportSchema = true"))
        assertTrue(database.contains("version = 1"))
        val history = main.resolve("kotlin/app/voxlocal/data/db/HistoryDao.kt").readText()
        assertFalse(history.contains("@Insert"))
        assertFalse(history.contains("INSERT"))

        val catalog = main.resolve("kotlin/app/voxlocal/data/catalog/FixtureCatalog.kt").readText()
        assertTrue(catalog.contains("isFixture = true"))
        assertTrue(catalog.contains("FixtureSpec.URL"))
        assertFalse(catalog.contains("ModelRole.Polish"))
        val entries = main.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.readText().contains("override val entries") }
            .map { it.name }
            .toList()
        assertEquals(listOf("FixtureCatalog.kt"), entries)
        val sentinel = main.resolve("kotlin/app/voxlocal/domain/model/FixtureSpec.kt").readText()
        assertTrue(sentinel.contains(".invalid"))
        assertTrue(sentinel.contains("f".repeat(64)))

        kotlinFiles(main.resolve("kotlin/app/voxlocal/ui")).forEach { file ->
            assertFalse(file.path, file.readText().contains("example.invalid"))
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
