package app.voxlocal

import android.util.Log

enum class LogLevel {
    Info,
    Warn,
}

enum class LogCode(val level: LogLevel) {
    SettingsReset(LogLevel.Warn),
    SettingsWriteFailed(LogLevel.Warn),
    DownloadTransition(LogLevel.Info),
    DownloadStopped(LogLevel.Warn),
    EngineLibraryLoaded(LogLevel.Info),
    EngineLibraryFailed(LogLevel.Warn),
    EngineLoaded(LogLevel.Info),
    EngineLoadFailed(LogLevel.Warn),
    SessionTransition(LogLevel.Info),
    SessionFailed(LogLevel.Warn),
    SpeechComputed(LogLevel.Info),
    PolishComputed(LogLevel.Info),
    CaptureOpened(LogLevel.Info),
    CaptureClosed(LogLevel.Info),
    CaptureDuck(LogLevel.Info),
    HistoryWriteFailed(LogLevel.Warn),
}

/**
 * Logcat codes only. There is no free-form message.
 * A string value is kept only for modelId, engineVersion, or state.
 */
object AppLog {
    private val stringKeys = setOf("modelId", "engineVersion", "state")

    fun event(code: LogCode, fields: Map<String, Any> = emptyMap()) {
        val line = render(code, fields, BuildConfig.DEBUG) ?: return
        if (!BuildConfig.DEBUG && code.level == LogLevel.Info) return
        val priority = if (code.level == LogLevel.Warn) Log.WARN else Log.INFO
        Log.println(priority, TAG, line)
    }

    /**
     * Returns the single log line, or null when the event must be dropped.
     * A disallowed string key throws in debug and is omitted in release.
     */
    internal fun render(code: LogCode, fields: Map<String, Any>, debug: Boolean): String? {
        val parts = ArrayList<String>(fields.size)
        for ((key, value) in fields) {
            when (value) {
                is Long -> parts += "$key=$value"
                is Int -> parts += "$key=${value.toLong()}"
                is String -> {
                    if (key !in stringKeys) {
                        if (debug) throw IllegalArgumentException("String log field $key")
                        continue
                    }
                    parts += "$key=$value"
                }
                else -> {
                    if (debug) throw IllegalArgumentException("Log field $key")
                    return null
                }
            }
        }
        return if (parts.isEmpty()) code.name else code.name + " " + parts.joinToString(" ")
    }

    private const val TAG = "VoxLocal"
}
