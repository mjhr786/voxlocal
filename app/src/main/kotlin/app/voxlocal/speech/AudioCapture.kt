package app.voxlocal.speech

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import app.voxlocal.domain.audio.CaptureBudget
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.channels.Channel

internal data class OpenedCapture(
    val record: AudioRecord,
    val sampleRateHz: Int,
    val readSizeBytes: Int,
)

/** 16 kHz first. One retry at 48 kHz. No third rate. */
internal fun openVoiceCapture(context: Context): OpenedCapture? =
    openAt(context, 16_000) ?: openAt(context, 48_000)

private fun openAt(context: Context, sampleRateHz: Int): OpenedCapture? {
    val minimum = AudioRecord.getMinBufferSize(
        sampleRateHz,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
    )
    if (minimum == AudioRecord.ERROR || minimum == AudioRecord.ERROR_BAD_VALUE || minimum <= 0) {
        return null
    }
    val readSize = CaptureBudget.readSizeBytes(minimum, sampleRateHz)
    val record = try {
        val builder = AudioRecord.Builder()
            .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRateHz)
                    .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(maxOf(minimum, readSize) * 2)
        if (Build.VERSION.SDK_INT >= 31) Api31Capture.setContext(builder, context)
        builder.build()
    } catch (error: IllegalArgumentException) {
        return null
    } catch (error: UnsupportedOperationException) {
        return null
    }
    if (record.state != AudioRecord.STATE_INITIALIZED) {
        record.release()
        return null
    }
    return OpenedCapture(record, sampleRateHz, readSize)
}

/**
 * Reads the microphone on its own thread and only offers frames to the channel.
 * A full channel is an overrun. The thread does not append to the file.
 */
internal class AudioCapture(
    private val opened: OpenedCapture,
    private val frames: Channel<ByteArray>,
) {
    private val running = AtomicBoolean(true)
    private var reader: Thread? = null

    fun start(onOverrun: () -> Unit, onReadError: () -> Unit) {
        val thread = Thread({
            val buffer = ByteArray(opened.readSizeBytes)
            while (running.get()) {
                val count = opened.record.read(buffer, 0, buffer.size)
                if (!running.get()) break
                if (count < 0) {
                    onReadError()
                    break
                }
                if (count == 0) continue
                val slice = buffer.copyOf(count)
                if (frames.trySend(slice).isFailure) {
                    if (running.get()) onOverrun()
                    break
                }
            }
        }, "voxlocal-mic")
        thread.isDaemon = true
        reader = thread
        thread.start()
    }

    fun stop() {
        running.set(false)
        try {
            opened.record.stop()
        } catch (error: IllegalStateException) {
            // Already stopped, or not started yet.
        }
        frames.close()
    }

    fun joinReader() {
        reader?.join(1_000)
    }

    fun release() {
        try {
            opened.record.release()
        } catch (error: IllegalStateException) {
            // Already released.
        }
    }
}
