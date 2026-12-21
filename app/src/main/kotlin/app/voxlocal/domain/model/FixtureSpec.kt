package app.voxlocal.domain.model

/**
 * The only production catalog row until a phone measurement is written into the speech-model ADR.
 * The digest is a sentinel, not a hash copied from a model card.
 */
object FixtureSpec {
    val SPEECH_ID = ModelId("fixture-asr")
    const val DISPLAY_NAME = "Fixture ASR (not a real model)"
    const val VERSION = "fixture"
    const val URL = "https://example.invalid/fixture/asr-small.gguf"
    const val SIZE_BYTES = 32L
    const val FIXTURE_SHA256_SENTINEL =
        "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
    const val LICENSE_NAME = "fixture"
    const val ATTRIBUTION = "Fixture. Not a real model."
    const val MINIMUM_RAM_BYTES = 0L
}
