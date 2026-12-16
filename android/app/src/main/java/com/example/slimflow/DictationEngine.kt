package com.example.slimflow

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

sealed class DictationResult {
    object Silent : DictationResult()
    object Filtered : DictationResult()
    data class Text(
        val text: String,
        val kind: OutputKind = OutputKind.RAW,
        val notice: String? = null
    ) : DictationResult()
    data class Mode(val mode: DictationMode, val notice: String? = null) : DictationResult()
    data class Error(val message: String) : DictationResult()
}

/**
 * Shared pipeline for the bubble and the test box:
 * silence check -> Groq Whisper -> silence phrase filter -> commands, cleanup, list, rewrite, translate.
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
                                else -> {
                                    val processor = SpeechProcessor(
                                        GroqChatModel(prefs.apiKey),
                                        AppModes.controller
                                    )
                                    when (val out = processor.process(text, prefs.cleanDictation)) {
                                        SpeechOutcome.Silent -> DictationResult.Silent
                                        is SpeechOutcome.ModeCommand -> DictationResult.Mode(out.mode, out.notice)
                                        is SpeechOutcome.Typed -> DictationResult.Text(out.text, out.kind, out.notice)
                                        is SpeechOutcome.Failed -> DictationResult.Error(out.message)
                                    }
                                }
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
