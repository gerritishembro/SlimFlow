package com.example.slimflow

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

sealed class DictationResult {
    object Silent : DictationResult()
    object Filtered : DictationResult()
    data class Text(val text: String) : DictationResult()
    data class Error(val message: String) : DictationResult()
}

/**
 * Shared pipeline for the bubble and the test box:
 * silence check -> Groq request (temperature 0) -> silence phrase filter.
 */
object DictationEngine {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun process(context: Context, recording: Recording, onResult: (DictationResult) -> Unit) {
        val appContext = context.applicationContext
        worker.execute {
            val result: DictationResult = try {
                val samples = recording.toShorts()
                if (SilenceCheck.isSilent(samples, recording.sampleRate)) {
                    DictationResult.Silent
                } else {
                    val prefs = Prefs(appContext)
                    val wav = WavEncoder.encode(recording.pcm, recording.sampleRate)
                    when (val res = GroqClient.transcribe(wav, prefs.apiKey, prefs.language)) {
                        is GroqResult.Err -> DictationResult.Error(res.message)
                        is GroqResult.Ok -> {
                            val text = res.text.trim()
                            when {
                                text.isEmpty() -> DictationResult.Silent
                                PhraseFilter.isHallucination(text) -> DictationResult.Filtered
                                else -> DictationResult.Text(text)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                DictationResult.Error("Transcription failed")
            }
            main.post { onResult(result) }
        }
    }
}
