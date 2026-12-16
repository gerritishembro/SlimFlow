package com.example.slimflow

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream

/** 16 kHz mono PCM 16-bit recording, the format Whisper likes. */
data class Recording(val pcm: ByteArray, val sampleRate: Int) {
    val sampleCount: Int get() = pcm.size / 2
    val durationMs: Long get() = sampleCount * 1000L / sampleRate

    fun toShorts(): ShortArray {
        val n = pcm.size / 2
        val out = ShortArray(n)
        for (i in 0 until n) {
            val lo = pcm[i * 2].toInt() and 0xFF
            val hi = pcm[i * 2 + 1].toInt()
            out[i] = ((hi shl 8) or lo).toShort()
        }
        return out
    }
}

/**
 * Records only between start() and stop()/cancel().
 * The microphone is never open while the bubble is idle.
 */
class AudioRecorder {
    companion object {
        const val SAMPLE_RATE = 16000
        private const val MAX_SECONDS = 120
    }

    @Volatile private var running = false
    private var record: AudioRecord? = null
    private var thread: Thread? = null
    private var out = ByteArrayOutputStream()

    @Volatile var lastError: String? = null
        private set

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        lastError = null
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            lastError = "Microphone not available"
            return false
        }
        val rec = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf * 2, SAMPLE_RATE / 2)
            )
        } catch (e: Exception) {
            lastError = "Microphone not available"
            null
        } ?: return false

        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            lastError = "Microphone not available"
            return false
        }
        try {
            rec.startRecording()
        } catch (e: Exception) {
            rec.release()
            lastError = "Microphone not available"
            return false
        }
        if (rec.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            rec.release()
            lastError = "Microphone not available"
            return false
        }

        record = rec
        out = ByteArrayOutputStream()
        running = true
        thread = Thread {
            val buf = ShortArray(1600) // 100 ms
            val bytes = ByteArray(3200)
            val maxSamples = SAMPLE_RATE * MAX_SECONDS
            var total = 0
            try {
                while (running && total < maxSamples) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n > 0) {
                        for (i in 0 until n) {
                            val v = buf[i].toInt()
                            bytes[i * 2] = (v and 0xFF).toByte()
                            bytes[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
                        }
                        synchronized(out) { out.write(bytes, 0, n * 2) }
                        total += n
                    } else if (n < 0) {
                        break
                    }
                }
            } catch (_: Exception) {
            }
        }.also {
            it.isDaemon = true
            it.start()
        }
        return true
    }

    fun stop(): Recording? {
        if (!running) return null
        running = false
        try { thread?.join(600) } catch (_: InterruptedException) {}
        try { record?.stop() } catch (_: Exception) {}
        try { record?.release() } catch (_: Exception) {}
        record = null
        thread = null
        val bytes = synchronized(out) { out.toByteArray() }
        out = ByteArrayOutputStream()
        if (bytes.isEmpty()) return null
        return Recording(bytes, SAMPLE_RATE)
    }

    fun cancel() {
        running = false
        try { thread?.join(300) } catch (_: InterruptedException) {}
        try { record?.stop() } catch (_: Exception) {}
        try { record?.release() } catch (_: Exception) {}
        record = null
        thread = null
        synchronized(out) { out.reset() }
    }
}
