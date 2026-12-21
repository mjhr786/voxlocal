package app.voxlocal

import android.app.Application
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class VoxLocalApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var appGraph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        appGraph = AppGraph.from(this)
        appScope.launch {
            // Library load and Room repair stay off the main thread.
            appGraph.publishEngineVersion()
            appGraph.models.reconcileOnStartup()
        }
    }
}

/** Deletes leftover PCM. History never stores these files. */
internal fun sweepTemporaryAudio(cacheDir: File) {
    val directory = File(cacheDir, "audio")
    if (!directory.isDirectory) return
    directory.listFiles()?.forEach { file ->
        if (file.isFile) file.delete()
    }
}
