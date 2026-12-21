package app.voxlocal.speech

import android.content.AttributionSource
import android.content.Context
import android.content.ContextParams
import android.media.AudioRecord
import android.os.Build
import android.speech.RecognitionService
import androidx.annotation.RequiresApi

/** Loaded only on API 31 and newer, where attribution and setContext exist. */
@RequiresApi(31)
internal object Api31Capture {
    private val sources = HashMap<String, AttributionSource>()

    fun remember(sessionId: String, callback: RecognitionService.Callback) {
        sources[sessionId] = callback.callingAttributionSource
    }

    fun forget(sessionId: String) {
        sources.remove(sessionId)
    }

    fun context(base: Context, sessionId: String): Context {
        val source = sources[sessionId] ?: return base
        return try {
            base.createContext(
                ContextParams.Builder().setNextAttributionSource(source).build(),
            )
        } catch (rejected: RuntimeException) {
            base
        }
    }

    fun setContext(builder: AudioRecord.Builder, context: Context) {
        builder.setContext(context)
    }
}

internal fun captureContext(base: Context, sessionId: String): Context {
    if (Build.VERSION.SDK_INT < 31) return base
    return Api31Capture.context(base, sessionId)
}

internal fun rememberAttribution(sessionId: String, callback: RecognitionService.Callback) {
    if (Build.VERSION.SDK_INT < 31) return
    Api31Capture.remember(sessionId, callback)
}

internal fun forgetAttribution(sessionId: String) {
    if (Build.VERSION.SDK_INT < 31) return
    Api31Capture.forget(sessionId)
}
