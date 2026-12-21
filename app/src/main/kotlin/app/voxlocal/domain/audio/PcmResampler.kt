package app.voxlocal.domain.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Converts capture PCM to 16 kHz mono.
 * 16 kHz is copied. An integer multiple is low-pass filtered, then decimated.
 * Any other positive rate is linear interpolation. Rate 0 is rejected.
 * The 31-tap window is an unmeasured starting point. Tests check length and DC only.
 */
object PcmResampler {
    const val OUTPUT_RATE_HZ = 16_000
    private const val TAPS = 31
    private const val CUTOFF_HZ = 7_600

    fun to16k(samples: ShortArray, inputRateHz: Int): ShortArray {
        require(inputRateHz > 0) { "sample rate" }
        if (samples.isEmpty()) return ShortArray(0)
        if (inputRateHz == OUTPUT_RATE_HZ) return samples.copyOf()
        if (inputRateHz % OUTPUT_RATE_HZ == 0) {
            val factor = inputRateHz / OUTPUT_RATE_HZ
            val filtered = lowPass(samples, inputRateHz)
            val count = samples.size / factor
            return ShortArray(count) { index -> filtered[index * factor] }
        }
        return interpolate(samples, inputRateHz)
    }

    private fun lowPass(samples: ShortArray, inputRateHz: Int): ShortArray {
        val kernel = kernel(inputRateHz)
        val center = (TAPS - 1) / 2
        return ShortArray(samples.size) { index ->
            var sum = 0.0
            for (tap in kernel.indices) {
                val source = (index + tap - center).coerceIn(0, samples.lastIndex)
                sum += samples[source] * kernel[tap]
            }
            sum.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun kernel(inputRateHz: Int): DoubleArray {
        val center = (TAPS - 1) / 2
        val cycles = CUTOFF_HZ.toDouble() / inputRateHz.toDouble()
        val weights = DoubleArray(TAPS)
        for (index in weights.indices) {
            val offset = index - center
            val window = 0.54 - 0.46 * cos(2.0 * PI * index / (TAPS - 1))
            val sinc = if (offset == 0) {
                2.0 * cycles
            } else {
                sin(2.0 * PI * cycles * offset) / (PI * offset)
            }
            weights[index] = sinc * window
        }
        val gain = weights.sum()
        if (gain != 0.0) {
            for (index in weights.indices) weights[index] /= gain
        }
        return weights
    }

    private fun interpolate(samples: ShortArray, inputRateHz: Int): ShortArray {
        val count = ((samples.size.toLong() * OUTPUT_RATE_HZ) / inputRateHz).toInt()
        if (count <= 0) return ShortArray(0)
        return ShortArray(count) { index ->
            val position = index.toDouble() * inputRateHz / OUTPUT_RATE_HZ
            val left = position.toInt().coerceIn(0, samples.lastIndex)
            val right = (left + 1).coerceAtMost(samples.lastIndex)
            val fraction = position - left
            val mixed = samples[left] * (1.0 - fraction) + samples[right] * fraction
            mixed.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }
}

/** Little-endian PCM16 as captured. A trailing odd byte is dropped. */
object Pcm16Mono {
    fun fromLittleEndian(bytes: ByteArray): ShortArray {
        val count = bytes.size / 2
        return ShortArray(count) { index ->
            val offset = index * 2
            val low = bytes[offset].toInt() and 0xff
            val high = bytes[offset + 1].toInt()
            ((high shl 8) or low).toShort()
        }
    }
}

/** Read size and the byte ceiling. Neither value is a speed measurement. */
object CaptureBudget {
    fun readSizeBytes(minBufferBytes: Int, sampleRateHz: Int): Int {
        val frame20ms = sampleRateHz * 2 / 50
        return maxOf(minBufferBytes, frame20ms).coerceAtLeast(2)
    }

    fun byteCeiling(sampleRateHz: Int, capSeconds: Int, oneReadBytes: Int): Long =
        sampleRateHz.toLong() * 2L * capSeconds.toLong() + oneReadBytes.toLong()
}

/** Monotonic milliseconds. Production uses the elapsed realtime clock. */
fun interface ElapsedClock {
    fun elapsedRealtime(): Long
}
