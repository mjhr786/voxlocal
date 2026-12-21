package app.voxlocal.data.catalog

import app.voxlocal.domain.model.CatalogEntry
import app.voxlocal.domain.model.FixtureSpec
import app.voxlocal.domain.model.ModelCatalog
import app.voxlocal.domain.model.ModelFormat
import app.voxlocal.domain.model.ModelRole
import app.voxlocal.domain.model.ShippingEngine

/** The shipping list. One speech fixture. No polish row and no real model URL. */
object FixtureCatalog : ModelCatalog {
    val speech = CatalogEntry(
        id = FixtureSpec.SPEECH_ID,
        displayName = FixtureSpec.DISPLAY_NAME,
        version = FixtureSpec.VERSION,
        languages = listOf("en"),
        role = ModelRole.Speech,
        format = ModelFormat.Gguf,
        engineId = ShippingEngine.ID,
        url = FixtureSpec.URL,
        sizeBytes = FixtureSpec.SIZE_BYTES,
        sha256Hex = FixtureSpec.FIXTURE_SHA256_SENTINEL,
        licenseName = FixtureSpec.LICENSE_NAME,
        attribution = FixtureSpec.ATTRIBUTION,
        minimumRamBytes = FixtureSpec.MINIMUM_RAM_BYTES,
        abi = ShippingEngine.ABI,
        isFixture = true,
    )

    override val entries: List<CatalogEntry> = listOf(speech)
}
