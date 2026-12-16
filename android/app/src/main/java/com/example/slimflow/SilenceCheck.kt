package com.example.slimflow

import kotlin.math.sqrt

/**
 * Quiet or very short clips are skipped before any network request.
 * A clip is silent when it is shorter than MIN_DURATION_MS, or its energy is very low.
 */
object SilenceCheck {
    const val MIN_DURATION_MS = 300L
    const val MIN_RMS = 280.0      // 16-bit RMS, about -41 dBFS
    const val MIN_PEAK = 700.0

    fun isSilent(pcm: ShortArray, sampleRate: Int): Boolean {
        if (pcm.isEmpty()) return true
        val durationMs = pcm.size * 1000L / sampleRate
        if (durationMs < MIN_DURATION_MS) return true
        var sumSq = 0.0
        var peak = 0.0
        for (s in pcm) {
            val v = s.toDouble()
            sumSq += v * v
            val a = if (v < 0) -v else v
            if (a > peak) peak = a
        }
        if (peak < MIN_PEAK) return true
        val rms = sqrt(sumSq / pcm.size)
        return rms < MIN_RMS
    }
}

/**
 * Drops the known Whisper silence phrases ("thank you", "bedankt", ...).
 * Matching ignores case, punctuation and extra spaces.
 */
object PhraseFilter {
    private val BLOCKED_RAW = setOf(
        "[blank_audio]", "(silence)", "[silence]", "(music)", "[music]", "♪", "...", "…"
    )

    private val BLOCKED = setOf(
        // English
        "thank you", "thankyou", "thanks", "thank you very much", "thanks a lot",
        "thanks a lot for watching", "thank you for watching", "thanks for watching",
        "thank you for listening", "thanks for listening", "thank you for joining",
        "thanks for joining", "please subscribe", "like and subscribe", "subscribe",
        "bye", "bye bye", "goodbye", "bye-bye",
        // Dutch
        "bedankt", "bedankt voor het kijken", "bedankt voor het luisteren",
        "bedankt voor je aandacht", "bedankt voor uw aandacht",
        "dank je", "dank je wel", "dank u", "dank u wel", "dankjewel", "dankuwel",
        "tot ziens", "doei", "doei doei",
        // Subtitling artifacts
        "amara org", "ondertiteld door", "ondertiteling door"
    )

    fun isHallucination(text: String): Boolean {
        val raw = text.trim().lowercase()
        if (raw.isEmpty()) return true
        if (raw in BLOCKED_RAW) return true
        val norm = normalize(raw)
        if (norm.isEmpty()) return true
        return norm in BLOCKED
    }

    private fun normalize(s: String): String {
        val sb = StringBuilder(s.length)
        var lastSpace = true
        for (ch in s) {
            when {
                ch.isLetterOrDigit() -> {
                    sb.append(ch)
                    lastSpace = false
                }
                else -> if (!lastSpace) {
                    sb.append(' ')
                    lastSpace = true
                }
            }
        }
        return sb.toString().trim()
    }
}
