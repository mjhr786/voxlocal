package app.voxlocal

import android.app.Application
import java.io.File

class VoxLocalApp : Application() {
    lateinit var appGraph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        appGraph = AppGraph(this)
        sweepTemporaryAudio(cacheDir)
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
