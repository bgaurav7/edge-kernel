package io.github.bgaurav7.edgekernel.sample.presentation.media

import android.annotation.SuppressLint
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

    @SuppressLint("MissingPermission")
    fun start() {
        val rate = WavEncoder.SAMPLE_RATE
        val buffer = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT) * 2
        val r = AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, buffer)
        check(r.state == AudioRecord.STATE_INITIALIZED) { "Microphone is not available." }
        pcm.reset()
        record = r
        r.startRecording()
        worker = Thread {
            val chunk = ByteArray(buffer)
            while (r.recordingState == AudioRecord.RECORDSTATE_RECORDING && pcm.size() < MAX_BYTES) {
                val n = r.read(chunk, 0, chunk.size)
                if (n > 0) synchronized(pcm) { pcm.write(chunk, 0, n) }
            }
        }.also { it.start() }
    }

    /** Stops and returns the WAV bytes. */
    fun stop(): ByteArray {
        record?.stop()
        worker?.join()
        record?.release()
        record = null
        return WavEncoder.encode(synchronized(pcm) { pcm.toByteArray() })
    }

    private companion object {
        // shortcut: 30 s cap, the longest clip the model is known to take is Unverified; lower it if long clips fail.
        const val MAX_BYTES = WavEncoder.SAMPLE_RATE * 2 * 30
    }
}
