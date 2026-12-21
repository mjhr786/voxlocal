package app.voxlocal.engine

/** The only JNI surface. [transcribe] runs from [TranscribeCppEngine] finish. */
internal interface SpeechNative {
    fun version(): String

    fun load(path: String): Long

    fun transcribe(handle: Long, pcm: ShortArray, sampleRate: Int, trim: Boolean): Array<String>

    fun unload(handle: Long)

    fun cancel(handle: Long)
}

internal class NativeBridge {
    external fun nativeVersion(): String

    external fun nativeLoad(path: String): Long

    external fun nativeTranscribe(handle: Long, pcm: ShortArray, sampleRate: Int, trim: Boolean): Array<String>

    external fun nativeUnload(handle: Long)

    external fun nativeCancel(handle: Long)
}

internal object JniSpeechNative : SpeechNative {
    private val bridge: NativeBridge by lazy {
        System.loadLibrary("voxlocal_speech")
        NativeBridge()
    }

    override fun version(): String = bridge.nativeVersion()

    override fun load(path: String): Long = bridge.nativeLoad(path)

    override fun transcribe(handle: Long, pcm: ShortArray, sampleRate: Int, trim: Boolean): Array<String> =
        bridge.nativeTranscribe(handle, pcm, sampleRate, trim)

    override fun unload(handle: Long) = bridge.nativeUnload(handle)

    override fun cancel(handle: Long) = bridge.nativeCancel(handle)
}
