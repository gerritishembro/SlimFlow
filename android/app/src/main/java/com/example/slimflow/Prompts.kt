package com.example.slimflow

/** System prompts for the Groq chat model. Kept short for low latency. */
object Prompts {
    const val CLEAN_SYSTEM = "You clean up dictated speech for typing. " +
        "Remove filler words (uh, uhm, um, ehm, eh, like, you know, sort of, kind of, zeg maar, je weet wel, nou), stutters and repeated words. " +
        "Fix self-corrections by keeping only the final version: 'at 9pm, wait no, I mean 6pm' becomes 'at 6pm'; 'Monday, no sorry, Tuesday' becomes 'Tuesday'; fix Dutch forms the same way. " +
        "Fix punctuation, capitalization and small grammar slips. " +
        "Keep the speaker's meaning, language and wording style. Do not make it formal and do not add new information. " +
        "Reply with only the cleaned text."

    fun rewriteSystem(style: RewriteStyle): String {
        val instruction = when (style) {
            RewriteStyle.FORMAL -> "Make it clear, polished and formal, but natural and not stiff."
            RewriteStyle.CASUAL -> "Make it relaxed and casual, like natural everyday speech in writing."
            RewriteStyle.SHORTER -> "Make it shorter while keeping the same meaning and key details."
            RewriteStyle.PROFESSIONAL -> "Make it professional, clear and business-like."
        }
        return "Rewrite the user's text. $instruction Keep the same language as the input. " +
            "Reply with only the rewritten text, with no notes or quotes."
    }

    fun translateSystem(language: String): String =
        "Translate the user's text to $language. Reply with only the translation. " +
            "Do not add notes, quotes or extra text."
}
