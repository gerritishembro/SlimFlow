package com.example.slimflow

sealed class ModelResult {
    data class Ok(val text: String) : ModelResult()
    data class Err(val message: String) : ModelResult()
}

/** A small text model that takes a system prompt and a user text. */
interface ChatModel {
    fun complete(system: String, user: String): ModelResult
}

/** Builds the JSON body for the Groq chat completions API. Pure Kotlin so tests can check it. */
object ChatRequest {
    const val MODEL = "openai/gpt-oss-20b"

    fun body(system: String, user: String, model: String = MODEL, temperature: Int = 0): String {
        return "{\"model\":\"" + escape(model) + "\"," +
            "\"temperature\":" + temperature + "," +
            "\"messages\":[" +
            "{\"role\":\"system\",\"content\":\"" + escape(system) + "\"}," +
            "{\"role\":\"user\",\"content\":\"" + escape(user) + "\"}" +
            "]}"
    }

    fun escape(text: String): String {
        val sb = StringBuilder(text.length + 16)
        for (ch in text) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch < ' ') sb.append(String.format("\\u%04x", ch.code)) else sb.append(ch)
            }
        }
        return sb.toString()
    }
}
