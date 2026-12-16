package com.example.slimflow

import org.junit.Assert.assertTrue
import org.junit.Test

class ChatRequestTest {

    @Test
    fun bodyUsesCleanupModelAndZeroTemperature() {
        val body = ChatRequest.body("sys", "hello")
        assertTrue(body.contains("\"model\":\"openai/gpt-oss-20b\""))
        assertTrue(body.contains("\"temperature\":0"))
        assertTrue(body.contains("\"role\":\"system\""))
        assertTrue(body.contains("\"role\":\"user\""))
    }

    @Test
    fun bodyEscapesQuotesAndNewlines() {
        val body = ChatRequest.body("say \"hi\"", "line1\nline2")
        assertTrue(body.contains("say \\\"hi\\\""))
        assertTrue(body.contains("line1\\nline2"))
    }

    @Test
    fun promptsMentionTheirRules() {
        assertTrue(Prompts.CLEAN_SYSTEM.contains("filler"))
        assertTrue(Prompts.CLEAN_SYSTEM.contains("self-corrections"))
        assertTrue(Prompts.CLEAN_SYSTEM.contains("Do not make it formal"))
        assertTrue(Prompts.translateSystem("Chinese").contains("Chinese"))
        assertTrue(Prompts.rewriteSystem(RewriteStyle.FORMAL).contains("formal"))
        assertTrue(Prompts.rewriteSystem(RewriteStyle.CASUAL).contains("casual"))
        assertTrue(Prompts.rewriteSystem(RewriteStyle.SHORTER).contains("shorter"))
        assertTrue(Prompts.rewriteSystem(RewriteStyle.PROFESSIONAL).contains("professional"))
    }
}
