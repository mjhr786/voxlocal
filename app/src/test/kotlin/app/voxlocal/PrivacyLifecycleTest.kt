package app.voxlocal

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Prompt 10 lock. Section 8 of the baseline is checked against the source tree.
 * A phone is not required for these rows.
 */
class PrivacyLifecycleTest {
    @Test
    fun backupRulesExcludeHistoryAndModelsFromCloudAndDeviceTransfer() {
        val main = sourceRoot().resolve("main")
        val names = listOf(
            """<exclude domain="database" path="lvt.db" />""",
            """<exclude domain="database" path="lvt.db-wal" />""",
            """<exclude domain="database" path="lvt.db-shm" />""",
            """<exclude domain="file" path="models" />""",
        )
        val full = main.resolve("res/xml/backup_rules.xml").readText()
        names.forEach { line -> assertTrue(full, full.contains(line)) }

        val extraction = main.resolve("res/xml/data_extraction_rules.xml").readText()
        val cloud = block(extraction, "cloud-backup")
        val transfer = block(extraction, "device-transfer")
        names.forEach { line ->
            assertTrue(line, cloud.contains(line))
            assertTrue(line, transfer.contains(line))
        }

        val graph = main.resolve("kotlin/app/voxlocal/AppGraph.kt").readText()
        assertTrue(graph.contains("context.noBackupFilesDir"))
        assertTrue(graph.contains("AudioCache(context.cacheDir)"))
        val files = main.resolve("kotlin/app/voxlocal/data/files/ManagedModelFiles.kt").readText()
        assertTrue(files.contains("noBackupFilesDir"))
    }

    @Test
    fun cleartextIsOffAndTheClientStaysOnHttps() {
        val main = sourceRoot().resolve("main")
        val manifest = main.resolve("AndroidManifest.xml").readText()
        assertTrue(manifest.contains("""android:usesCleartextTraffic="false""""))
        assertFalse(manifest.contains("""usesCleartextTraffic="true""""))
        val network = main.resolve("res/xml/network_security_config.xml").readText()
        assertTrue(network.contains("""cleartextTrafficPermitted="false""""))
        assertFalse(network.contains("""cleartextTrafficPermitted="true""""))

        val client = main.resolve("kotlin/app/voxlocal/data/download/OkHttpDownloadClient.kt").readText()
        assertTrue(client.contains(".followRedirects(false)"))
        assertTrue(client.contains(".followSslRedirects(false)"))
        assertTrue(client.contains("""request.url.scheme != "https""""))
        assertTrue(client.contains("VoxLocal/"))
    }

    @Test
    fun releaseLoggingHasNoFreeFormStringAndNoDirectLogCalls() {
        val main = sourceRoot().resolve("main")
        val log = main.resolve("kotlin/app/voxlocal/AppLog.kt").readText()
        assertTrue(log.contains("""setOf("modelId", "engineVersion", "state")"""))
        assertTrue(log.contains("BuildConfig.DEBUG"))
        assertTrue(log.contains("code.level == LogLevel.Info"))

        kotlinFiles(main.resolve("kotlin")).forEach { file ->
            val text = file.readText()
            if (file.name != "AppLog.kt") {
                assertFalse(file.path, text.contains("android.util.Log"))
            }
            assertFalse(file.path, text.contains("getPrimaryClip"))
            assertFalse(file.path, text.contains("com.google.firebase"))
            assertFalse(file.path, text.contains("io.sentry"))
        }
    }

    @Test
    fun manifestPermissionsMatchTheBaseline() {
        val manifest = sourceRoot().resolve("main/AndroidManifest.xml").readText()
        val names = Regex("""<uses-permission android:name="([^"]+)"""")
            .findAll(manifest)
            .map { it.groupValues[1] }
            .toList()
        assertEquals(
            listOf(
                "android.permission.INTERNET",
                "android.permission.RECORD_AUDIO",
                "android.permission.FOREGROUND_SERVICE",
                "android.permission.FOREGROUND_SERVICE_MICROPHONE",
                "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
                "android.permission.POST_NOTIFICATIONS",
            ),
            names,
        )
        listOf(
            "MANAGE_EXTERNAL_STORAGE",
            "BIND_ACCESSIBILITY_SERVICE",
            "SYSTEM_ALERT_WINDOW",
            "READ_CONTACTS",
            "WRITE_CONTACTS",
            "ACCESS_FINE_LOCATION",
            "ACCESS_COARSE_LOCATION",
            "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS",
            "READ_EXTERNAL_STORAGE",
            "WRITE_EXTERNAL_STORAGE",
            "BIND_ALLOW_ACTIVITY_STARTS",
            "QUERY_ALL_PACKAGES",
            "READ_PHONE_STATE",
        ).forEach { forbidden ->
            assertFalse(forbidden, manifest.contains(forbidden))
        }
        assertTrue(manifest.contains("""android:foregroundServiceType="microphone""""))
        assertTrue(manifest.contains("""android:foregroundServiceType="dataSync""""))
        assertTrue(manifest.contains("androidx.work.impl.foreground.SystemForegroundService"))
        assertTrue(manifest.contains("""tools:node="merge""""))
    }

    @Test
    fun releaseMinifyIsOnAndDebugStaysOff() {
        val gradle = listOf(File("app/build.gradle.kts"), File("build.gradle.kts"))
            .first { it.isFile }
            .readText()
        assertTrue(gradle.contains("isMinifyEnabled = true"))
        assertTrue(gradle.contains("isMinifyEnabled = false"))
        assertTrue(gradle.contains("isShrinkResources = true"))
        assertEquals(2, Regex("isMinifyEnabled").findAll(gradle).count())

        val rules = listOf(File("app/proguard-rules.pro"), File("proguard-rules.pro"))
            .first { it.isFile }
            .readText()
        assertTrue(rules.contains("app.voxlocal.engine.NativeBridge"))
        assertTrue(rules.contains("app.voxlocal.engine.PolishNativeBridge"))
        assertTrue(rules.contains("native <methods>;"))
    }

    @Test
    fun aFailedDownloadDoesNotReplaceTheVerifiedFile() {
        val executor = sourceRoot()
            .resolve("main/kotlin/app/voxlocal/data/download/DownloadExecutor.kt")
            .readText()
        val finish = executor.substring(
            executor.indexOf("private suspend fun finish"),
            executor.indexOf("private suspend fun persistProgress"),
        )
        assertTrue(finish.contains("partial.delete()"))
        assertTrue(finish.contains("files.promote"))
        assertFalse(finish.contains("deleteManaged"))
        assertTrue(finish.indexOf("partial.delete()") < finish.indexOf("files.promote"))

        val store = sourceRoot()
            .resolve("main/kotlin/app/voxlocal/data/files/NoBackupModelFileStore.kt")
            .readText()
        assertTrue(store.contains("managedBackupRelative"))
        val partial = store.substring(
            store.indexOf("fun deletePartial"),
            store.indexOf("fun absoluteFinal"),
        )
        assertTrue(partial.contains("partialRelative"))
        assertFalse(partial.contains("finalRelative"))
    }

    @Test
    fun recordingStopsOnCancelFocusLossAndDestructionAndDuckDoesNot() {
        val main = sourceRoot().resolve("main/kotlin/app/voxlocal")
        val focus = main.resolve("speech/AudioFocus.kt").readText()
        assertTrue(focus.contains("AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> onDuck()"))
        assertTrue(focus.contains("-> onLoss()"))

        val service = main.resolve("speech/RecorderService.kt").readText()
        val duck = service.lines().first { it.contains("onDuck") }
        val loss = service.lines().first { it.contains("onLoss") }
        assertFalse(duck.contains("focusLost"))
        assertTrue(loss.contains("focusLost"))
        val destroyed = service.substring(service.indexOf("override fun onDestroy()"))
        assertTrue(destroyed.contains("abandoned"))
        assertTrue(destroyed.contains("audio?.stop()"))

        val dictation = main.resolve("speech/InProcessDictation.kt").readText()
        assertTrue(dictation.contains("ReleaseMic -> capture?.release()"))
        assertTrue(dictation.contains("DiscardAudio -> discard()"))
        val abandoned = dictation.substring(
            dictation.lastIndexOf("fun abandoned"),
            dictation.indexOf("private fun isLive"),
        )
        assertTrue(abandoned.contains("AudioInterrupted"))

        val clipboard = sourceRoot().resolve("main/kotlin/app/voxlocal/AndroidTranscriptClipboard.kt").readText()
        assertFalse(clipboard.contains("getPrimaryClip"))
        assertTrue(clipboard.contains("clearPrimaryClip"))
        val ime = main.resolve("speech/VoiceInputMethodService.kt").readText()
        val hidden = ime.substring(ime.indexOf("fun onWindowHidden()"), ime.indexOf("fun onWindowShown()"))
        assertFalse(hidden.contains("clearIfReturning"))
        assertTrue(ime.contains("clearIfReturning"))
    }

    private fun block(xml: String, tag: String): String {
        val start = xml.indexOf("<$tag")
        val end = xml.indexOf("</$tag>")
        assertTrue("$tag present", start >= 0 && end > start)
        return xml.substring(start, end)
    }

    private fun sourceRoot(): File {
        val candidates = listOf(File("src"), File("app/src"))
        return candidates.firstOrNull { it.isDirectory }
            ?: error("No app sources from ${File(".").absolutePath}")
    }

    private fun kotlinFiles(root: File): List<File> =
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
}
