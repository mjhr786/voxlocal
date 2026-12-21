package app.voxlocal.data.download

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex

/** One transfer per model. A handoff tells a cancelled worker not to rewrite the row. */
internal object DownloadLocks {
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val handoff = ConcurrentHashMap.newKeySet<String>()

    fun mutex(modelId: String): Mutex = locks.computeIfAbsent(modelId) { Mutex() }

    fun beginHandoff(modelId: String) {
        handoff.add(modelId)
    }

    fun endHandoff(modelId: String) {
        handoff.remove(modelId)
    }

    fun isHandoff(modelId: String): Boolean = modelId in handoff
}
