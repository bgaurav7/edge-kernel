package io.github.bgaurav7.edgekernel.sample.presentation.media

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import io.github.bgaurav7.edgekernel.sample.domain.WavEncoder
import java.io.ByteArrayOutputStream

/** Records the microphone as 16 kHz mono WAV. Needs RECORD_AUDIO granted before [start]. */
class PcmRecorder {
    private var record: AudioRecord? = null
    private var worker: Thread? = null
    private val pcm = ByteArrayOutputStream()

    /**
     * [onEnd] runs on the worker thread once capture ends: null when it hit the length cap or was stopped,
     * otherwise the read failure. The caller decides what to do; the microphone is still held until [stop] or [cancel].
     */
    fun start(onEnd: (Throwable?) -> Unit) {
        val rate = WavEncoder.SAMPLE_RATE
        val buffer = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT) * 2
        val r = try {
            AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, buffer)
        } catch (e: SecurityException) {
            throw IllegalStateException("Microphone permission is not granted.", e)
        }
        if (r.state != AudioRecord.STATE_INITIALIZED) {
            r.release()
            error("Microphone is not available.")
        }
        pcm.reset()
        record = r
        r.startRecording()
        worker = Thread {
            val chunk = ByteArray(buffer)
            var failure: Throwable? = null
            while (r.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                val n = r.read(chunk, 0, chunk.size)
                if (n < 0) {
                    failure = IllegalStateException("Microphone read failed ($n).")
                    break
                }
                if (synchronized(pcm) { pcm.write(chunk, 0, n); pcm.size() >= MAX_BYTES }) break
            }
            onEnd(failure)
        }.also { it.start() }
    }

    /** Stops and returns the WAV bytes. */
    fun stop(): ByteArray {
        cancel()
        return WavEncoder.encode(synchronized(pcm) { pcm.toByteArray() })
    }

    /** Stops and releases the microphone, keeping nothing. Safe to call twice. */
    fun cancel() {
        record?.stop()
        worker?.join()
        record?.release()
        record = null
        worker = null
    }

    private companion object {
        // shortcut: 30 s cap, the longest clip the model is known to take is Unverified; lower it if long clips fail.
        const val MAX_BYTES = WavEncoder.SAMPLE_RATE * 2 * 30
    }
}
