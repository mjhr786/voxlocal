package app.voxlocal.domain.audio

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PcmResamplerTest {
    @Test
    fun sixteenKilohertzKeepsItsLength() {
        val input = shortArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        val output = PcmResampler.to16k(input, 16_000)
        assertEquals(input.size, output.size)
        assertNotSame(input, output)
        assertTrue(input.contentEquals(output))
    }

    @Test
    fun fortyEightKilohertzDecimatesByThree() {
        val input = ShortArray(9) { 1_000 }
        val output = PcmResampler.to16k(input, 48_000)
        assertEquals(3, output.size)
        output.forEach { sample ->
            assertTrue(abs(sample - 1_000) <= 3)
        }
    }

    @Test
    fun directCurrentStaysNearTheConstant() {
        val input = ShortArray(48) { 8_000 }
        val output = PcmResampler.to16k(input, 48_000)
        assertEquals(16, output.size)
        output.forEach { sample ->
            assertTrue(abs(sample - 8_000) <= 3)
        }
    }

    @Test
    fun emptyInputStaysEmpty() {
        assertEquals(0, PcmResampler.to16k(ShortArray(0), 16_000).size)
        assertEquals(0, PcmResampler.to16k(ShortArray(0), 48_000).size)
    }

    @Test
    fun aZeroRateIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            PcmResampler.to16k(shortArrayOf(1), 0)
        }
    }

    @Test
    fun aNonMultipleRateInterpolates() {
        val output = PcmResampler.to16k(ShortArray(100) { 100 }, 44_100)
        assertTrue(output.isNotEmpty())
        assertTrue(output.size != 100)
    }

    @Test
    fun littleEndianRoundTripAndReadSize() {
        val bytes = byteArrayOf(0xE8.toByte(), 0x03, 0x00, 0x00)
        val samples = Pcm16Mono.fromLittleEndian(bytes)
        assertEquals(2, samples.size)
        assertEquals(1000, samples[0].toInt())
        assertEquals(0, samples[1].toInt())
        assertEquals(640, CaptureBudget.readSizeBytes(minBufferBytes = 100, sampleRateHz = 16_000))
        assertEquals(1_920_000L + 640L, CaptureBudget.byteCeiling(16_000, 60, 640))
    }
}
