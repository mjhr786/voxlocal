package app.voxlocal.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class StorageSizeTest {
    @Test
    fun shippingModelsUseMegabytes() {
        assertEquals("269.8 MB", formatStorageSize(WhisperSmall.SIZE_BYTES))
        assertEquals("491.4 MB", formatStorageSize(QwenPolish.SIZE_BYTES))
    }

    @Test
    fun gigabytesAndSmallValuesKeepAReadableUnit() {
        assertEquals("1.5 GB", formatStorageSize(1_500_000_000L))
        assertEquals("2 GB", formatStorageSize(2_000_000_000L))
        assertEquals("1 GB", formatStorageSize(999_950_000L))
        assertEquals("1 MB", formatStorageSize(1_000_000L))
        assertEquals("500 KB", formatStorageSize(500_000L))
        assertEquals("32 bytes", formatStorageSize(FixtureSpec.SIZE_BYTES))
        assertEquals("0 bytes", formatStorageSize(0L))
    }
}
