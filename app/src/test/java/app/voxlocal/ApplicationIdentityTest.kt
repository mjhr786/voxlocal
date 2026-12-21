package app.voxlocal

import org.junit.Assert.assertEquals
import org.junit.Test

class ApplicationIdentityTest {
    @Test
    fun applicationId_isTheSettledId() {
        assertEquals("app.voxlocal", BuildConfig.APPLICATION_ID)
    }
}
