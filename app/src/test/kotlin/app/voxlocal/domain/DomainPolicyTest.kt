package app.voxlocal.domain

import app.voxlocal.domain.audio.DurationCapPolicy
import app.voxlocal.domain.settings.Settings
import app.voxlocal.domain.text.cleanup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DomainPolicyTest {
    @Test
    fun capStaysInsideOneToSixty() {
        assertEquals(60, DurationCapPolicy.ABSOLUTE_MAX_SECONDS)
        assertEquals(60, DurationCapPolicy.DEFAULT_SECONDS)
        assertEquals(1, DurationCapPolicy.clamp(0))
        assertEquals(1, DurationCapPolicy.clamp(Int.MIN_VALUE))
        assertEquals(1, DurationCapPolicy.clamp(1))
        assertEquals(60, DurationCapPolicy.clamp(60))
        assertEquals(60, DurationCapPolicy.clamp(61))
        assertEquals(60, DurationCapPolicy.clamp(Int.MAX_VALUE))
    }

    @Test
    fun settingsRejectAnUnclampedCap() {
        assertThrows(IllegalArgumentException::class.java) {
            Settings(
                onboardingComplete = false,
                trailingSpace = false,
                durationCapSeconds = 61,
            )
        }
    }

    @Test
    fun cleanupTrimsCollapsesAndOptionallyAddsOneSpace() {
        assertEquals("Hello, world!", cleanup("  Hello,   world! \n", trailingSpace = false))
        assertEquals("Hello, world! ", cleanup("  Hello,   world! \n", trailingSpace = true))
        assertEquals("", cleanup(" \n\t ", trailingSpace = true))
        assertEquals("a b", cleanup("a\tb", trailingSpace = false))
    }
}
