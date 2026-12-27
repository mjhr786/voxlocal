package app.voxlocal.domain.model

/**
 * The one language-model file the app can download.
 * Size and SHA-256 are the Hub file identity fetched on 27 December 2026.
 * Peak memory and polish duration are unmeasured. This row is not an approval.
 */
object QwenPolish {
    val ID = ModelId("qwen2.5-0.5b-instruct")
    const val DISPLAY_NAME = "Qwen 0.5B"
    const val VERSION = "Q4_K_M"
    const val URL =
        "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/9217f5db79a29953eb74d5343926648285ec7e67/qwen2.5-0.5b-instruct-q4_k_m.gguf"
    const val SIZE_BYTES = 491_400_032L
    const val SHA256 = "74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db"
    const val LICENSE_NAME = "Apache-2.0"
    const val ATTRIBUTION =
        "Qwen2.5 0.5B Instruct, quant Q4_K_M. The weight card is Apache-2.0. " +
            "Upstream checkpoint Qwen/Qwen2.5-0.5B-Instruct."
    const val MINIMUM_RAM_BYTES = 0L
    const val REVISION = "9217f5db79a29953eb74d5343926648285ec7e67"
}
