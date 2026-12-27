package app.voxlocal.data.catalog

import app.voxlocal.domain.model.CatalogEntry
import app.voxlocal.domain.model.ModelCatalog
import app.voxlocal.domain.model.ModelFormat
import app.voxlocal.domain.model.ModelRole
import app.voxlocal.domain.model.PolishEngine
import app.voxlocal.domain.model.QwenPolish
import app.voxlocal.domain.model.ShippingEngine
import app.voxlocal.domain.model.WhisperSmall

/** The list the app ships. One speech file, one language-model file, and the fixture. */
object ShippingCatalog : ModelCatalog {
    val speech = CatalogEntry(
        id = WhisperSmall.ID,
        displayName = WhisperSmall.DISPLAY_NAME,
        version = WhisperSmall.VERSION,
        languages = listOf("multilingual"),
        role = ModelRole.Speech,
        format = ModelFormat.Gguf,
        engineId = ShippingEngine.ID,
        url = WhisperSmall.URL,
        sizeBytes = WhisperSmall.SIZE_BYTES,
        sha256Hex = WhisperSmall.SHA256,
        licenseName = WhisperSmall.LICENSE_NAME,
        attribution = WhisperSmall.ATTRIBUTION,
        minimumRamBytes = WhisperSmall.MINIMUM_RAM_BYTES,
        abi = ShippingEngine.ABI,
        isFixture = false,
    )

    val polish = CatalogEntry(
        id = QwenPolish.ID,
        displayName = QwenPolish.DISPLAY_NAME,
        version = QwenPolish.VERSION,
        languages = listOf("en"),
        role = ModelRole.Polish,
        format = ModelFormat.Gguf,
        engineId = PolishEngine.ID,
        url = QwenPolish.URL,
        sizeBytes = QwenPolish.SIZE_BYTES,
        sha256Hex = QwenPolish.SHA256,
        licenseName = QwenPolish.LICENSE_NAME,
        attribution = QwenPolish.ATTRIBUTION,
        minimumRamBytes = QwenPolish.MINIMUM_RAM_BYTES,
        abi = PolishEngine.ABI,
        isFixture = false,
    )

    override val entries: List<CatalogEntry> = listOf(speech, polish, FixtureCatalog.speech)
}
