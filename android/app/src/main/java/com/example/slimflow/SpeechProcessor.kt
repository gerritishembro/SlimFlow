package com.example.slimflow

enum class OutputKind { CLEAN, RAW, LIST, TRANSLATED, REWRITTEN }

sealed class SpeechOutcome {
    object Silent : SpeechOutcome()
    data class ModeCommand(val mode: DictationMode, val notice: String? = null) : SpeechOutcome()
    data class Typed(val text: String, val kind: OutputKind, val notice: String? = null) : SpeechOutcome()
    data class Failed(val message: String) : SpeechOutcome()
}

/**
 * Turns one Whisper transcript into typed text.
 * Handles voice commands, list formatting, cleanup, rewrite mode and translation mode.
 */
class SpeechProcessor(private val model: ChatModel, private val modes: ModeController) {

    fun process(rawText: String, cleanEnabled: Boolean): SpeechOutcome {
        val text = rawText.trim()
        if (text.isEmpty()) return SpeechOutcome.Silent

        val command = CommandParser.parse(text)
        if (command is VoiceCommand.Cancel && modes.mode.isActive) {
            modes.reset()
            return SpeechOutcome.ModeCommand(DictationMode.Normal, "Mode cancelled")
        }
        if (command is VoiceCommand.EnterMode) {
            modes.set(command.mode)
            return SpeechOutcome.ModeCommand(command.mode, null)
        }
        if (command is VoiceCommand.InlineList) {
            val list = ListFormatter.format(command.itemsText, cleanFillers = cleanEnabled)
            if (list.isBlank()) {
                modes.set(DictationMode.BulletList)
                return SpeechOutcome.ModeCommand(DictationMode.BulletList, null)
            }
            modes.reset()
            return SpeechOutcome.Typed(list, OutputKind.LIST)
        }

        val mode = modes.mode
        if (mode == DictationMode.BulletList) {
            val list = ListFormatter.format(text, cleanFillers = cleanEnabled)
            if (list.isBlank()) return SpeechOutcome.Silent
            modes.reset()
            return SpeechOutcome.Typed(list, OutputKind.LIST)
        }

        // Cleanup runs first, before translation and rewrite.
        val cleaned: String
        var kind = OutputKind.RAW
        if (cleanEnabled) {
            val res = model.complete(Prompts.CLEAN_SYSTEM, text)
            if (res is ModelResult.Ok && res.text.trim().isNotEmpty()) {
                cleaned = res.text.trim()
                kind = OutputKind.CLEAN
            } else {
                cleaned = text
            }
        } else {
            cleaned = text
        }

        return when (mode) {
            is DictationMode.Translate -> translate(mode.language, cleaned)
            is DictationMode.Rewrite -> rewrite(mode.style, cleaned)
            else -> SpeechOutcome.Typed(cleaned, kind)
        }
    }

    private fun translate(language: String, input: String): SpeechOutcome {
        return when (val res = model.complete(Prompts.translateSystem(language), input)) {
            is ModelResult.Err -> SpeechOutcome.Failed(res.message)
            is ModelResult.Ok -> {
                val out = res.text.trim()
                if (out.isEmpty()) SpeechOutcome.Failed("Empty translation")
                else {
                    modes.reset()
                    SpeechOutcome.Typed(out, OutputKind.TRANSLATED)
                }
            }
        }
    }

    private fun rewrite(style: RewriteStyle, input: String): SpeechOutcome {
        return when (val res = model.complete(Prompts.rewriteSystem(style), input)) {
            is ModelResult.Err -> SpeechOutcome.Failed(res.message)
            is ModelResult.Ok -> {
                val out = res.text.trim()
                if (out.isEmpty()) SpeechOutcome.Failed("Empty rewrite")
                else {
                    modes.reset()
                    SpeechOutcome.Typed(out, OutputKind.REWRITTEN)
                }
            }
        }
    }
}
