package app.voxlocal.data.catalog

import app.voxlocal.domain.model.DownloadState
import app.voxlocal.domain.model.PolishEngine
import app.voxlocal.domain.model.QwenPolish
import app.voxlocal.domain.model.WhisperSmall
import app.voxlocal.domain.model.notDownloadedJob
import app.voxlocal.domain.screen.ModelTransferPhase
import app.voxlocal.domain.screen.modelDetailState
import app.voxlocal.domain.screen.modelsScreenState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShippingCatalogTest {
    @Test
    fun theSpeechFileIsDownloadableAndTheFixtureIsNot() {
        val speech = ShippingCatalog.speech
        assertEquals(WhisperSmall.ID, speech.id)
        assertEquals("Whisper Small", speech.displayName)
        assertEquals("Q8_0", speech.version)
        assertEquals(listOf("multilingual"), speech.languages)
        assertFalse(speech.displayName.contains(".en"))
        assertTrue(speech.url.startsWith("https://"))
        assertEquals(WhisperSmall.SIZE_BYTES, speech.sizeBytes)
        assertEquals(WhisperSmall.SHA256, speech.sha256Hex)
        assertEquals("Apache-2.0", speech.licenseName)
        assertEquals(WhisperSmall.REVISION, speech.url.substringAfter("/resolve/").substringBefore("/"))
        assertFalse(speech.isFixture)
        assertTrue(ShippingCatalog.entries.any { it.isFixture })

        val polish = ShippingCatalog.polish
        assertEquals(QwenPolish.ID, polish.id)
        assertEquals("Qwen 0.5B", polish.displayName)
        assertEquals("Q4_K_M", polish.version)
        assertEquals(listOf("en"), polish.languages)
        assertEquals(PolishEngine.ID, polish.engineId)
        assertEquals(QwenPolish.SIZE_BYTES, polish.sizeBytes)
        assertEquals(QwenPolish.SHA256, polish.sha256Hex)
        assertEquals("Apache-2.0", polish.licenseName)
        assertFalse(polish.isFixture)

        val models = ShippingCatalog.modelsScreenState()
        assertTrue(models.downloadsAvailable)
        assertFalse(models.transcriptionAvailable)
        assertTrue(models.polishAvailable)
        assertEquals("Qwen 0.5B", models.polish.single().displayName)
        assertEquals(ModelTransferPhase.NotDownloaded, models.polish.single().phase)
        assertEquals(ModelTransferPhase.NotDownloaded, models.speech.first { !it.fixture }.phase)
        assertEquals(ModelTransferPhase.Unavailable, models.speech.first { it.fixture }.phase)

        val detail = ShippingCatalog.modelDetailState()
        assertEquals("Whisper Small", detail.displayName)
        assertFalse(detail.fixture)
        assertTrue(detail.downloadsAvailable)
        assertEquals(ModelTransferPhase.NotDownloaded, detail.phase)

        val fixture = FixtureCatalog.modelsScreenState()
        assertFalse(fixture.downloadsAvailable)
        assertTrue(FixtureCatalog.modelDetailState().fixture)
    }

    @Test
    fun progressFollowsTheJobAndDoesNotOpenTheFixture() {
        val job = notDownloadedJob(WhisperSmall.ID, 1L).copy(
            state = DownloadState.Downloading,
            bytesDownloaded = 32L,
        )
        val row = ShippingCatalog.modelsScreenState(listOf(job)).speech.first { it.id == WhisperSmall.ID.value }
        assertEquals(ModelTransferPhase.Downloading, row.phase)
        assertEquals(32L, row.bytesDownloaded)
        assertEquals(WhisperSmall.SIZE_BYTES, row.sizeBytes)
    }
}
