package app.voxlocal.data.catalog

import app.voxlocal.domain.model.CatalogEntry
import app.voxlocal.domain.model.ModelCatalog
import app.voxlocal.domain.model.ModelFormat
import app.voxlocal.domain.model.ModelRole
import app.voxlocal.domain.model.ShippingEngine
import app.voxlocal.domain.model.WhisperSmall

/** The list the app ships. One real speech file, plus the fixture that cannot be downloaded. */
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

    override val entries: List<CatalogEntry> = listOf(speech, FixtureCatalog.speech)
}
