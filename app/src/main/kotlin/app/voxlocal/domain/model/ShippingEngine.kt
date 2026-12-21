package app.voxlocal.domain.model

/** The engine a file must match before it can become active. Production binds TranscribeCppEngine. */
object ShippingEngine {
    const val ID = "transcribe.cpp"
    val FORMAT = ModelFormat.Gguf
    const val ABI = "arm64-v8a"
}
