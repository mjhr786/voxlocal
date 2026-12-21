package app.voxlocal.domain.model

/**
 * The one speech file the app can download.
 * Size and SHA-256 are from the bytes fetched on 21 December 2026.
 * Speed is unmeasured. This row is not an approval.
 */
object WhisperSmall {
    val ID = ModelId("whisper-small")
    const val DISPLAY_NAME = "Whisper Small"
    const val VERSION = "Q8_0"
    const val URL =
        "https://huggingface.co/handy-computer/whisper-small-gguf/resolve/4afdc7942ecf1997f359deae48a63506b062eac4/whisper-small-Q8_0.gguf"
    const val SIZE_BYTES = 269_751_136L
    const val SHA256 = "9b9c8811bbcc82a7766f0fb0925614bdacb0923b2cc630daeac17108b655b860"
    const val LICENSE_NAME = "Apache-2.0"
    const val ATTRIBUTION =
        "OpenAI Whisper small, multilingual, quant Q8_0. The weight card is Apache-2.0. " +
            "Upstream checkpoint openai/whisper-small at 973afd2."
    const val MINIMUM_RAM_BYTES = 0L
    const val REVISION = "4afdc7942ecf1997f359deae48a63506b062eac4"
}
