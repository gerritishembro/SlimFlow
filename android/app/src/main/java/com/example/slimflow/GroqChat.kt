package com.example.slimflow

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Calls the Groq chat completions API with the cleanup model. */
object GroqChat {
    const val ENDPOINT = "https://api.groq.com/openai/v1/chat/completions"
    private const val CONNECT_TIMEOUT_MS = 15000
    private const val READ_TIMEOUT_MS = 60000

    fun complete(apiKey: String, system: String, user: String): ModelResult {
        val key = apiKey.trim()
        if (key.isEmpty()) return ModelResult.Err("Add your Groq API key in Settings")
        val payload = ChatRequest.body(system = system, user = user).toByteArray(Charsets.UTF_8)
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Authorization", "Bearer $key")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
                setFixedLengthStreamingMode(payload.size)
            }
            conn.outputStream.use { it.write(payload) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) return ModelResult.Err(errorMessage(code))
            val json = JSONObject(text)
            val content = json.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content", "")
                ?: ""
            val result = content.trim()
            if (result.isEmpty()) return ModelResult.Err("Groq returned no text")
            return ModelResult.Ok(result)
        } catch (e: IOException) {
            return ModelResult.Err("No connection to Groq")
        } catch (e: Exception) {
            return ModelResult.Err("Text cleanup failed")
        } finally {
            conn?.disconnect()
        }
    }

    private fun errorMessage(code: Int): String {
        return when (code) {
            401, 403 -> "Groq API key is not valid"
            429 -> "Groq rate limit. Try again soon"
            in 500..599 -> "Groq service is busy. Try again"
            else -> "Groq error $code"
        }
    }
}

class GroqChatModel(private val apiKey: String) : ChatModel {
    override fun complete(system: String, user: String): ModelResult =
        GroqChat.complete(apiKey, system, user)
}
