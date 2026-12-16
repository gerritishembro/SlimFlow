package com.example.slimflow

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object WavEncoder {
    /** Wraps raw 16-bit PCM in a WAV header (mono, 16 kHz). */
    fun encode(pcm: ByteArray, sampleRate: Int, channels: Int = 1, bitsPerSample: Int = 16): ByteArray {
        val dataLen = pcm.size
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val out = ByteArrayOutputStream(44 + dataLen)

        fun le32(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF)
            out.write((v shr 24) and 0xFF)
        }

        fun le16(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }

        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        le32(36 + dataLen)
        out.write("WAVE".toByteArray(Charsets.US_ASCII))
        out.write("fmt ".toByteArray(Charsets.US_ASCII))
        le32(16)
        le16(1) // PCM
        le16(channels)
        le32(sampleRate)
        le32(byteRate)
        le16(blockAlign)
        le16(bitsPerSample)
        out.write("data".toByteArray(Charsets.US_ASCII))
        le32(dataLen)
        out.write(pcm)
        return out.toByteArray()
    }
}

sealed class GroqResult {
    data class Ok(val text: String) : GroqResult()
    data class Err(val message: String) : GroqResult()
}

/** Groq Whisper transcription request, same shape as the PC app: temperature 0, language nl/en or omitted. */
object GroqClient {
    const val ENDPOINT = "https://api.groq.com/openai/v1/audio/transcriptions"
    const val MODEL = "whisper-large-v3-turbo"
    private const val CONNECT_TIMEOUT_MS = 15000
    private const val READ_TIMEOUT_MS = 60000

    fun transcribe(wav: ByteArray, apiKey: String, language: String): GroqResult {
        val key = apiKey.trim()
        if (key.isEmpty()) return GroqResult.Err("Add your Groq API key in Settings")

        val boundary = "----SlimFlow" + System.currentTimeMillis()
        val body = ByteArrayOutputStream()

        fun field(name: String, value: String) {
            body.write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
            body.write("Content-Disposition: form-data; name=\"$name\"\r\n\r\n".toByteArray(Charsets.UTF_8))
            body.write(value.toByteArray(Charsets.UTF_8))
            body.write("\r\n".toByteArray(Charsets.UTF_8))
        }

        fun part(name: String, filename: String, contentType: String, data: ByteArray) {
            body.write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
            body.write(
                "Content-Disposition: form-data; name=\"$name\"; filename=\"$filename\"\r\n"
                    .toByteArray(Charsets.UTF_8)
            )
            body.write("Content-Type: $contentType\r\n\r\n".toByteArray(Charsets.UTF_8))
            body.write(data)
            body.write("\r\n".toByteArray(Charsets.UTF_8))
        }

        part("file", "audio.wav", "audio/wav", wav)
        field("model", MODEL)
        field("temperature", "0")
        field("response_format", "json")
        if (language == "nl" || language == "en") field("language", language)
        body.write("--$boundary--\r\n".toByteArray(Charsets.UTF_8))
        val payload = body.toByteArray()

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Authorization", "Bearer $key")
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                setRequestProperty("Accept", "application/json")
                setFixedLengthStreamingMode(payload.size)
            }
            conn.outputStream.use { it.write(payload) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) return GroqResult.Err(errorMessage(code, text))
            val json = JSONObject(text)
            return GroqResult.Ok(json.optString("text", "").trim())
        } catch (e: IOException) {
            return GroqResult.Err("No connection to Groq")
        } catch (e: Exception) {
            return GroqResult.Err("Transcription failed")
        } finally {
            conn?.disconnect()
        }
    }

    private fun errorMessage(code: Int, body: String): String {
        val serverMsg = try {
            JSONObject(body).optJSONObject("error")?.optString("message", "") ?: ""
        } catch (_: Exception) {
            ""
        }
        return when (code) {
            401, 403 -> "Groq API key is not valid"
            429 -> "Groq rate limit. Try again soon"
            in 500..599 -> "Groq service is busy. Try again"
            else -> if (serverMsg.isNotBlank()) "Groq: " + serverMsg.take(120) else "Groq error $code"
        }
    }
}
