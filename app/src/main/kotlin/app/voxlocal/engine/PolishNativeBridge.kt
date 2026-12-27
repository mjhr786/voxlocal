package app.voxlocal.engine

/** JNI surface for the polish library. It does not share method names with speech. */
internal interface PolishNative {
    fun version(): String

    fun load(path: String): Long

    fun complete(handle: Long, transcript: String): String

    fun unload(handle: Long)

    fun cancel(handle: Long)
}

internal class PolishNativeBridge {
    external fun nativePolishVersion(): String

    external fun nativePolishLoad(path: String): Long

    external fun nativePolishComplete(handle: Long, transcript: String): String

    external fun nativePolishUnload(handle: Long)

    external fun nativePolishCancel(handle: Long)
}

internal object JniPolishNative : PolishNative {
    private val bridge: PolishNativeBridge by lazy {
        System.loadLibrary("voxlocal_polish")
        PolishNativeBridge()
    }

    override fun version(): String = bridge.nativePolishVersion()

    override fun load(path: String): Long = bridge.nativePolishLoad(path)

    override fun complete(handle: Long, transcript: String): String =
        bridge.nativePolishComplete(handle, transcript)

    override fun unload(handle: Long) = bridge.nativePolishUnload(handle)

    override fun cancel(handle: Long) = bridge.nativePolishCancel(handle)
}
