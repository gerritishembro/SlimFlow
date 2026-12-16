package com.example.slimflow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechProcessorTest {

    private class FakeModel : ChatModel {
        val calls = mutableListOf<Pair<String, String>>()
        private val replies = ArrayDeque<ModelResult>()

        fun reply(text: String): FakeModel {
            replies.addLast(ModelResult.Ok(text))
            return this
        }

        fun fail(message: String): FakeModel {
            replies.addLast(ModelResult.Err(message))
            return this
        }

        override fun complete(system: String, user: String): ModelResult {
            calls.add(system to user)
            if (replies.isEmpty()) return ModelResult.Err("No fake reply")
            return replies.removeFirst()
        }
    }

    private fun newProcessor(model: FakeModel, modes: ModeController) = SpeechProcessor(model, modes)

    private fun rewriteMode(style: RewriteStyle) =
        SpeechOutcome.ModeCommand(DictationMode.Rewrite(style), null)

    // ---------- Clean dictation ----------

    @Test
    fun cleanDictationUsesChatModel() {
        val modes = ModeController()
        val raw = "uh at 9pm wait no I mean 6pm we meet at the station"
        val model = FakeModel().reply("At 6pm we meet at the station.")
        val out = newProcessor(model, modes).process(raw, true)
        assertEquals(SpeechOutcome.Typed("At 6pm we meet at the station.", OutputKind.CLEAN), out)
        assertEquals(1, model.calls.size)
        assertEquals(Prompts.CLEAN_SYSTEM, model.calls[0].first)
        assertEquals(raw, model.calls[0].second)
        assertEquals(DictationMode.Normal, modes.mode)
    }

    @Test
    fun rawSettingSkipsCleanup() {
        val modes = ModeController()
        val model = FakeModel()
        val raw = "uh butter milk"
        val out = newProcessor(model, modes).process(raw, false)
        assertEquals(SpeechOutcome.Typed(raw, OutputKind.RAW), out)
        assertTrue(model.calls.isEmpty())
    }

    @Test
    fun cleanupFailureFallsBackToRawText() {
        val modes = ModeController()
        val model = FakeModel().fail("No connection to Groq")
        val raw = "uh hello there"
        val out = newProcessor(model, modes).process(raw, true)
        assertEquals(SpeechOutcome.Typed(raw, OutputKind.RAW), out)
    }

    // ---------- List formatting ----------

    @Test
    fun inlineListIsTypedDirectlyWithoutModel() {
        val modes = ModeController()
        val model = FakeModel()
        val out = newProcessor(model, modes).process("grocery list uh butter milk and eggs", true)
        assertEquals(SpeechOutcome.Typed("- Butter\n- Milk\n- Eggs", OutputKind.LIST), out)
        assertTrue(model.calls.isEmpty())
        assertEquals(DictationMode.Normal, modes.mode)
    }

    @Test
    fun listModeWaitsForItemsThenResets() {
        val modes = ModeController()
        val model = FakeModel()
        val p = newProcessor(model, modes)
        val command = p.process("maak een lijst", true)
        assertEquals(SpeechOutcome.ModeCommand(DictationMode.BulletList, null), command)
        assertEquals(DictationMode.BulletList, modes.mode)
        assertEquals("List", modes.mode.label)
        val out = p.process("uh boter, melk en eieren", true)
        assertEquals(SpeechOutcome.Typed("- Boter\n- Melk\n- Eieren", OutputKind.LIST), out)
        assertEquals(DictationMode.Normal, modes.mode)
        assertTrue(model.calls.isEmpty())
    }

    // ---------- Rewrite mode ----------

    @Test
    fun rewriteFormalCleansFirstThenRewritesAndResets() {
        val modes = ModeController()
        val model = FakeModel().reply("Send me the file.").reply("Please send me the file.")
        val p = newProcessor(model, modes)
        val cmd = p.process("make this formal", true)
        assertEquals(rewriteMode(RewriteStyle.FORMAL), cmd)
        assertEquals("Formal", modes.mode.label)
        val out = p.process("uh send me the file", true)
        assertEquals(SpeechOutcome.Typed("Please send me the file.", OutputKind.REWRITTEN), out)
        assertEquals(2, model.calls.size)
        assertEquals(Prompts.CLEAN_SYSTEM, model.calls[0].first)
        assertEquals("uh send me the file", model.calls[0].second)
        assertEquals(Prompts.rewriteSystem(RewriteStyle.FORMAL), model.calls[1].first)
        assertEquals("Send me the file.", model.calls[1].second)
        assertEquals(DictationMode.Normal, modes.mode)
    }

    @Test
    fun rewriteStylesUseTheirOwnPromptAndReset() {
        val cases = listOf(
            "make this casual" to RewriteStyle.CASUAL,
            "make it shorter" to RewriteStyle.SHORTER,
            "make this professional" to RewriteStyle.PROFESSIONAL,
            "maak dit formeel" to RewriteStyle.FORMAL
        )
        for ((spoken, style) in cases) {
            val modes = ModeController()
            val model = FakeModel().reply("cleaned").reply("rewritten")
            val p = newProcessor(model, modes)
            assertEquals(rewriteMode(style), p.process(spoken, true))
            val out = p.process("input text", true)
            assertEquals(SpeechOutcome.Typed("rewritten", OutputKind.REWRITTEN), out)
            assertEquals(Prompts.rewriteSystem(style), model.calls[1].first)
            assertEquals(DictationMode.Normal, modes.mode)
        }
    }

    // ---------- Translation mode ----------

    @Test
    fun translationCleansFirstThenTranslatesAndResets() {
        val modes = ModeController()
        val model = FakeModel().reply("Good morning, how are you?").reply("早上好，你好吗？")
        val p = newProcessor(model, modes)
        val cmd = p.process("vertaal dit naar Chinees", true)
        assertEquals(SpeechOutcome.ModeCommand(DictationMode.Translate("Chinese"), null), cmd)
        assertEquals("Translate: Chinese", modes.mode.label)
        val out = p.process("uh goedemorgen hoe gaat het", true)
        assertEquals(SpeechOutcome.Typed("早上好，你好吗？", OutputKind.TRANSLATED), out)
        assertEquals(2, model.calls.size)
        assertEquals(Prompts.CLEAN_SYSTEM, model.calls[0].first)
        assertEquals("uh goedemorgen hoe gaat het", model.calls[0].second)
        assertEquals(Prompts.translateSystem("Chinese"), model.calls[1].first)
        assertEquals("Good morning, how are you?", model.calls[1].second)
        assertEquals(DictationMode.Normal, modes.mode)
    }

    @Test
    fun translationFailureKeepsModeForRetry() {
        val modes = ModeController()
        val model = FakeModel().reply("Hello.").fail("No connection to Groq")
        val p = newProcessor(model, modes)
        p.process("translate this to French", true)
        val out = p.process("uh hello", true)
        assertEquals(SpeechOutcome.Failed("No connection to Groq"), out)
        assertEquals(DictationMode.Translate("French"), modes.mode)
    }

    @Test
    fun translationWithoutCleanupSkipsCleanStep() {
        val modes = ModeController()
        val model = FakeModel().reply("Hallo.")
        val p = newProcessor(model, modes)
        p.process("translate this to Dutch", true)
        val out = p.process("hello", false)
        assertEquals(SpeechOutcome.Typed("Hallo.", OutputKind.TRANSLATED), out)
        assertEquals(1, model.calls.size)
        assertTrue(model.calls[0].first.contains("Dutch"))
        assertEquals("hello", model.calls[0].second)
        assertEquals(DictationMode.Normal, modes.mode)
    }

    // ---------- Mode state ----------

    @Test
    fun silenceAfterCommandKeepsMode() {
        val modes = ModeController()
        val p = newProcessor(FakeModel(), modes)
        p.process("translate this to French", true)
        assertEquals(SpeechOutcome.Silent, p.process("   ", true))
        assertEquals(DictationMode.Translate("French"), modes.mode)
        assertEquals(SpeechOutcome.Silent, p.process("", true))
        assertEquals(DictationMode.Translate("French"), modes.mode)
    }

    @Test
    fun cancelCommandResetsMode() {
        val modes = ModeController()
        val p = newProcessor(FakeModel(), modes)
        p.process("make this formal", true)
        val out = p.process("cancel", true)
        assertEquals(SpeechOutcome.ModeCommand(DictationMode.Normal, "Mode cancelled"), out)
        assertEquals(DictationMode.Normal, modes.mode)
        assertEquals(DictationMode.Normal.label, null)
        // A new command still works after cancel.
        assertEquals(rewriteMode(RewriteStyle.CASUAL), p.process("make it casual", true))
    }

    @Test
    fun dutchCancelResetsTranslationMode() {
        val modes = ModeController()
        val p = newProcessor(FakeModel(), modes)
        p.process("vertaal dit naar Chinees", true)
        assertEquals(SpeechOutcome.ModeCommand(DictationMode.Normal, "Mode cancelled"), p.process("laat maar", true))
        assertEquals(DictationMode.Normal, modes.mode)
    }

    @Test
    fun newCommandSwitchesActiveMode() {
        val modes = ModeController()
        val p = newProcessor(FakeModel(), modes)
        p.process("translate this to German", true)
        assertEquals(rewriteMode(RewriteStyle.FORMAL), p.process("make this formal", true))
        assertEquals(DictationMode.Rewrite(RewriteStyle.FORMAL), modes.mode)
    }

    @Test
    fun cancelInNormalModeTypesTheWordNormally() {
        val modes = ModeController()
        val model = FakeModel().reply("Stop.")
        val out = newProcessor(model, modes).process("stop", true)
        assertEquals(SpeechOutcome.Typed("Stop.", OutputKind.CLEAN), out)
        assertEquals(DictationMode.Normal, modes.mode)
    }
}
