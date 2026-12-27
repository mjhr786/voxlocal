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
            assertFalse(file.path, text.contains("import app.voxlocal.engine"))
        }
    }

    @Test
    fun catalogDoesNotOpenTheNetworkOrBackUpHistory() {
        val main = sourceRoot().resolve("main")
        val domain = main.resolve("kotlin/app/voxlocal/domain")
        val ui = main.resolve("kotlin/app/voxlocal/ui")
        listOf(domain, ui).forEach { root ->
            kotlinFiles(root).forEach { file ->
                val folded = file.readText().lowercase()
                assertFalse(file.path, folded.contains("okhttp"))
                assertFalse(file.path, folded.contains("workmanager"))
            }
        }
        main.walkTopDown()
            .filter { it.isFile && it.extension in setOf("kt", "xml") }
            .forEach { file ->
                val text = file.readText()
                val folded = text.lowercase()
                assertFalse(file.path, folded.contains("httpurlconnection"))
                assertFalse(file.path, folded.contains("java.net.url"))
                assertFalse(file.path, folded.contains("fallbacktodestructivemigration"))
            }

        listOf("data", "domain", "ui").forEach { pkg ->
            kotlinFiles(main.resolve("kotlin/app/voxlocal/$pkg")).forEach { file ->
                val text = file.readText()
                assertFalse(file.path, text.contains("RECORD_AUDIO"))
                assertFalse(file.path, text.contains("FOREGROUND_SERVICE_MICROPHONE"))
                assertFalse(file.path, text.contains("AudioRecord"))
                assertFalse(file.path, text.contains("RecorderService"))
            }
        }
        listOf("domain", "ui").forEach { pkg ->
            kotlinFiles(main.resolve("kotlin/app/voxlocal/$pkg")).forEach { file ->
                assertFalse(file.path, file.readText().contains("startForegroundService"))
            }
        }

        val client = main.resolve("kotlin/app/voxlocal/data/download/OkHttpDownloadClient.kt").readText()
        assertTrue(client.contains("fun createProductionClient(versionName: String)"))
        assertFalse(client.lowercase().contains("trustall"))
        assertFalse(client.contains("hostnameVerifier"))
        assertTrue(client.contains("scheme != \"https\""))

        val worker = main.resolve("kotlin/app/voxlocal/data/download/DownloadResumeWorker.kt").readText()
        assertFalse(worker.contains("ModelDownloadService"))
        assertFalse(worker.contains("startForegroundService"))
        assertFalse(worker.contains("AudioRecord"))
        assertTrue(worker.contains("FOREGROUND_SERVICE_TYPE_DATA_SYNC"))
        assertTrue(worker.contains("ExistingWorkPolicy").not())

        val resume = main.resolve("kotlin/app/voxlocal/data/download/WorkManagerResume.kt").readText()
        assertTrue(resume.contains("ExistingWorkPolicy.KEEP"))
        assertFalse(resume.contains("startForegroundService"))
        assertFalse(resume.contains("setExpedited"))

        val service = main.resolve("kotlin/app/voxlocal/data/download/ModelDownloadService.kt").readText()
        assertTrue(service.contains("START_NOT_STICKY"))
        assertTrue(service.contains("fun onTimeout(startId: Int)"))
        assertTrue(service.contains("fun onTimeout(startId: Int, fgsType: Int)"))
        assertFalse(service.contains("FOREGROUND_SERVICE_TYPE_MICROPHONE"))

        val interactive = main.resolve("kotlin/app/voxlocal/data/download/InteractiveDownload.kt").readText()
        assertTrue(interactive.contains("cancelUniqueWork"))
        assertTrue(interactive.contains("startForegroundService"))
        assertFalse(interactive.contains("ExistingWorkPolicy.KEEP"))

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
        assertTrue(manifest.contains("android.permission.INTERNET"))
        assertTrue(manifest.contains("android.permission.FOREGROUND_SERVICE_DATA_SYNC"))
        assertTrue(manifest.contains("android.permission.POST_NOTIFICATIONS"))
        assertTrue(manifest.contains("android:usesCleartextTraffic=\"false\""))
        assertTrue(manifest.contains("androidx.work.impl.foreground.SystemForegroundService"))
        assertTrue(manifest.contains("tools:node=\"merge\""))
        assertTrue(manifest.contains(".data.download.ModelDownloadService"))
        assertTrue(manifest.contains("android:foregroundServiceType=\"dataSync\""))
        assertTrue(manifest.contains("android.permission.RECORD_AUDIO"))
        assertTrue(manifest.contains("android.permission.FOREGROUND_SERVICE_MICROPHONE"))
        assertTrue(manifest.contains("android:name=\".speech.RecorderService\""))
        assertTrue(manifest.contains("android:foregroundServiceType=\"microphone\""))
        assertTrue(manifest.contains("android:exported=\"false\""))

        val database = main.resolve("kotlin/app/voxlocal/data/db/AppDatabase.kt").readText()
        assertTrue(database.contains("exportSchema = true"))
        assertTrue(database.contains("version = 1"))
        val history = main.resolve("kotlin/app/voxlocal/data/db/HistoryDao.kt").readText()
        assertTrue(history.contains("@Insert"))
        assertFalse(history.contains("INSERT INTO"))

        val catalog = main.resolve("kotlin/app/voxlocal/data/catalog/FixtureCatalog.kt").readText()
        assertTrue(catalog.contains("isFixture = true"))
        assertTrue(catalog.contains("FixtureSpec.URL"))
        assertFalse(catalog.contains("ModelRole.Polish"))
        val shipping = main.resolve("kotlin/app/voxlocal/data/catalog/ShippingCatalog.kt").readText()
        assertTrue(shipping.contains("isFixture = false"))
        assertTrue(shipping.contains("WhisperSmall"))
        assertTrue(shipping.contains("QwenPolish"))
        assertTrue(shipping.contains("FixtureCatalog.speech"))
        assertTrue(shipping.contains("ModelRole.Polish"))
        val entries = main.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.readText().contains("override val entries") }
            .map { it.name }
            .sorted()
            .toList()
        assertEquals(listOf("FixtureCatalog.kt", "ShippingCatalog.kt"), entries)
        val sentinel = main.resolve("kotlin/app/voxlocal/domain/model/FixtureSpec.kt").readText()
        assertTrue(sentinel.contains(".invalid"))
        assertTrue(sentinel.contains("f".repeat(64)))

        kotlinFiles(main.resolve("kotlin/app/voxlocal/ui")).forEach { file ->
            assertFalse(file.path, file.readText().contains("example.invalid"))
        }
    }

    @Test
    fun speechDoesNotImportUiDataOrEngine() {
        val speech = sourceRoot().resolve("main/kotlin/app/voxlocal/speech")
        assertTrue(speech.isDirectory)
        kotlinFiles(speech).forEach { file ->
            file.readLines().forEach { line ->
                assertFalse(file.path + ": " + line, line.startsWith("import app.voxlocal.ui"))
                assertFalse(file.path + ": " + line, line.startsWith("import app.voxlocal.data"))
                assertFalse(file.path + ": " + line, line.startsWith("import app.voxlocal.engine"))
            }
            val text = file.readText()
            assertFalse(file.path, text.contains("llama"))
        }
        val worker = sourceRoot().resolve("main/kotlin/app/voxlocal/data/download/DownloadResumeWorker.kt").readText()
        assertFalse(worker.contains("RecorderService"))
        assertFalse(worker.contains("RECORD_AUDIO"))
    }

    @Test
    fun recognitionServiceDoesNotOpenTheMicrophoneOrTheDownloader() {
        val main = sourceRoot().resolve("main")
        val service = main.resolve("kotlin/app/voxlocal/speech/AppRecognitionService.kt").readText()
        assertFalse(service.contains("startForegroundService"))
        assertFalse(service.contains("RecorderService"))
        assertFalse(service.contains("AudioRecord"))
        assertFalse(service.contains("ModelDownloadService"))
        assertTrue(service.contains("FLAG_ACTIVITY_NEW_TASK"))
        assertTrue(service.contains("onTriggerModelDownload"))
        assertTrue(service.contains("ERROR_CLIENT"))

        val panel = main.resolve("kotlin/app/voxlocal/speech/VoiceInputActivity.kt").readText()
        assertTrue(panel.contains("startForegroundService"))
        assertFalse(panel.contains("requestPermissions"))
        assertTrue(panel.contains("EXTRA_RESULTS_PENDINGINTENT"))

        val manifest = main.resolve("AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android.permission.BIND_RECOGNITION_SERVICE"))
        assertTrue(manifest.contains("android.speech.RecognitionService"))
        assertTrue(manifest.contains("android.speech.action.RECOGNIZE_SPEECH"))
        assertTrue(manifest.contains(".speech.AppRecognitionService"))
        assertTrue(manifest.contains(".speech.VoiceInputActivity"))
        assertTrue(manifest.contains("android:excludeFromRecents=\"true\""))
        assertTrue(manifest.contains("android:launchMode=\"singleTop\""))

        val meta = main.resolve("res/xml/recognition_service.xml").readText()
        assertTrue(meta.contains("<recognition-service"))
        assertFalse(meta.contains("on-device-recognition-service"))
        assertTrue(meta.contains("android:settingsActivity=\"app.voxlocal.MainActivity\""))
        assertTrue(meta.contains("android:selectableAsDefault=\"true\""))

        val activity = main.resolve("kotlin/app/voxlocal/MainActivity.kt").readText()
        assertTrue(activity.contains("SessionOrigin.InApp"))
    }

    @Test
    fun voiceInputMethodDoesNotOpenTheMicrophoneOrReadTheField() {
        val main = sourceRoot().resolve("main")
        val service = main.resolve("kotlin/app/voxlocal/speech/VoiceInputMethodService.kt").readText()
        assertFalse(service.contains("startForegroundService"))
        assertFalse(service.contains("RecorderService"))
        assertFalse(service.contains("AudioRecord"))
        assertFalse(service.contains("requestPermissions"))
        assertFalse(service.contains("switchToLastInputMethod"))
        assertFalse(service.contains("getTextBeforeCursor"))
        assertFalse(service.contains("getExtractedText"))
        assertFalse(service.contains("getSelectedText"))
        assertTrue(service.contains("FLAG_ACTIVITY_NEW_TASK"))
        val panel = main.resolve("kotlin/app/voxlocal/speech/VoiceImePanel.kt").readText()
        assertTrue(panel.contains("showInputMethodPicker"))
        assertFalse(panel.contains("getTextBeforeCursor"))
        assertFalse(panel.contains("commitText"))

        val committer = main.resolve("kotlin/app/voxlocal/speech/InputConnectionCommitter.kt").readText()
        assertTrue(committer.contains("commitText"))
        assertFalse(committer.contains("getTextBeforeCursor"))
        assertFalse(committer.contains("getExtractedText"))
        assertFalse(committer.contains("getSelectedText"))

        val manifest = main.resolve("AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android.permission.BIND_INPUT_METHOD"))
        assertTrue(manifest.contains("android.view.InputMethod"))
        assertTrue(manifest.contains(".speech.VoiceInputMethodService"))

        val meta = main.resolve("res/xml/voice_input_method.xml").readText()
        assertTrue(meta.contains("<input-method"))
        assertTrue(meta.contains("android:supportsSwitchingToNextInputMethod=\"true\""))
        assertTrue(meta.contains("android:imeSubtypeMode=\"voice\""))
        assertTrue(meta.contains("android:overridesImplicitlyEnabledSubtype=\"true\""))
        assertTrue(meta.contains("android:settingsActivity=\"app.voxlocal.MainActivity\""))
    }

    @Test
    fun theFloatingButtonDoesNotOpenTheMicrophoneOrReadSecrets() {
        val main = sourceRoot().resolve("main")
        val service = main.resolve("kotlin/app/voxlocal/speech/FieldAccessibilityService.kt").readText()
        assertFalse(service.contains("startForegroundService"))
        assertFalse(service.contains("RecorderService"))
        assertFalse(service.contains("AudioRecord"))
        assertFalse(service.contains("dispatchGesture"))
        assertFalse(service.contains("getTextBeforeCursor"))
        assertFalse(service.contains("getPrimaryClip"))
        assertTrue(service.contains("ACTION_SET_TEXT"))
        assertTrue(service.contains("isPassword"))
        assertFalse(service.contains("SessionOrigin.Bubble"))

        val overlay = main.resolve("kotlin/app/voxlocal/speech/BubbleOverlay.kt").readText()
        assertTrue(overlay.contains("TYPE_APPLICATION_OVERLAY"))
        assertTrue(overlay.contains("FLAG_NOT_FOCUSABLE"))
        assertTrue(overlay.contains("FLAG_NOT_TOUCH_MODAL"))
        assertFalse(overlay.contains("AudioRecord"))

        val trampoline = main.resolve("kotlin/app/voxlocal/speech/BubbleMicActivity.kt").readText()
        assertTrue(trampoline.contains("startForegroundService"))
        assertTrue(trampoline.contains("SessionOrigin.Bubble"))
        assertTrue(trampoline.contains("MicForegroundGate"))
        assertFalse(trampoline.contains("AudioRecord"))
        assertFalse(trampoline.contains("requestPermissions"))

        val manifest = main.resolve("AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android.permission.SYSTEM_ALERT_WINDOW"))
        assertTrue(manifest.contains("android.permission.BIND_ACCESSIBILITY_SERVICE"))
        assertTrue(manifest.contains(".speech.FieldAccessibilityService"))
        assertTrue(manifest.contains(".speech.BubbleMicActivity"))
        assertTrue(manifest.contains("android:taskAffinity=\"app.voxlocal.bubble\""))
        assertTrue(manifest.contains("android:exported=\"false\""))

        val xml = main.resolve("res/xml/accessibility_service.xml").readText()
        assertTrue(xml.contains("canRetrieveWindowContent=\"true\""))
        assertTrue(xml.contains("flagRetrieveInteractiveWindows"))
        assertFalse(xml.contains("canPerformGestures"))
        assertFalse(xml.contains("flagRequestFilterKeyEvents"))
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
