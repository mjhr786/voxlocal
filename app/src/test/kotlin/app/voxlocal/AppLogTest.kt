package app.voxlocal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class AppLogTest {
    @Test
    fun renderKeepsNumbersAndTheThreeStringKeys() {
        val line = AppLog.render(
            code = LogCode.SettingsReset,
            fields = linkedMapOf(
                "state" to "Idle",
                "modelId" to "fixture-asr",
                "engineVersion" to "0",
                "bytes" to 12,
            ),
            debug = true,
        )
        assertEquals("SettingsReset state=Idle modelId=fixture-asr engineVersion=0 bytes=12", line)
    }

    @Test
    fun renderRejectsAFreeFormStringInDebug() {
        assertThrows(IllegalArgumentException::class.java) {
            AppLog.render(
                code = LogCode.SettingsReset,
                fields = mapOf("transcript" to "hello"),
                debug = true,
            )
        }
    }

    @Test
    fun renderDropsAFreeFormStringInRelease() {
        val line = AppLog.render(
            code = LogCode.SettingsReset,
            fields = linkedMapOf("transcript" to "hello", "bytes" to 3L),
            debug = false,
        )
        assertEquals("SettingsReset bytes=3", line)
    }

    @Test
    fun renderDropsAnUnknownValueInRelease() {
        assertNull(
            AppLog.render(
                code = LogCode.SettingsReset,
                fields = mapOf("ratio" to 1.5),
                debug = false,
            ),
        )
    }
}
