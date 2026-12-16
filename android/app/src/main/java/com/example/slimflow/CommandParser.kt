package com.example.slimflow

/** A spoken command found in a Whisper transcript. */
sealed class VoiceCommand {
    /** Stop the active mode and go back to normal dictation. */
    object Cancel : VoiceCommand()

    /** Enter a mode and wait for the next sentence. */
    data class EnterMode(val mode: DictationMode) : VoiceCommand()

    /** Format the inline items as a bullet list right away. */
    data class InlineList(val itemsText: String) : VoiceCommand()
}

object CommandParser {
    private val CANCEL_PHRASES = setOf(
        "cancel", "cancel that", "cancel this", "cancel mode", "never mind", "nevermind",
        "forget it", "stop mode", "stop",
        "annuleer", "annuleer dat", "annuleer dit", "laat maar", "laat maar zitten", "stop maar"
    )

    private val LIST_EN = Regex(
        "^(?:please\\s+)?(?:" +
            "(?:make|create|write|do)\\s+(?:me\\s+)?(?:a\\s+|an\\s+)?(?:(?:grocery|shopping|to[\\s-]?do)\\s+)?list(?:\\s+(?:of|with))?|" +
            "(?:grocery|shopping|to[\\s-]?do)\\s+list" +
            ")[\\s:,-]*(.*)$",
        RegexOption.IGNORE_CASE
    )

    private val LIST_NL = Regex(
        "^(?:alsjeblieft\\s+|even\\s+)?(?:" +
            "(?:maak|schrijf|noteer)\\s+(?:even\\s+)?(?:een\\s+|'n\\s+|n\\s+)?(?:boodschappen\\s*lijst(?:je)?|lijst(?:je)?)(?:\\s+(?:van|met))?|" +
            "boodschappen\\s*lijst(?:je)?|lijstje" +
            ")[\\s:,-]*(.*)$",
        RegexOption.IGNORE_CASE
    )

    private val TRANSLATE_EN = Regex(
        "^(?:(?:please|can you|could you|would you)\\s+)?translate\\s+" +
            "(?:(?:this|it|that|the\\s+text|the\\s+sentence|this\\s+text|this\\s+sentence|my\\s+text)\\s+)?" +
            "(?:to|into|in)\\s+(.+)$",
        RegexOption.IGNORE_CASE
    )

    private val TRANSLATE_NL = Regex(
        "^(?:(?:alsjeblieft|graag|wil je|kun je|kan je)\\s+)?(?:vertaal|vertalen)\\s+" +
            "(?:(?:dit|dat|het|deze|mij|de\\s+tekst|deze\\s+tekst|deze\\s+zin)\\s+)?" +
            "(?:naar|in)\\s+(.+)$",
        RegexOption.IGNORE_CASE
    )

    private class StylePattern(val regex: Regex, val style: RewriteStyle)

    private val REWRITE_PATTERNS: List<StylePattern> = buildRewritePatterns()

    private fun buildRewritePatterns(): List<StylePattern> {
        val thingEn = "(?:this|it|that|the text|my text)"
        val thingNl = "(?:dit|het|dat|de tekst)"
        val softEn = "(?:(?:more|a bit|slightly|a little|really|very) )*"
        val softNl = "(?:(?:wat|iets|een beetje|meer) )*"
        val result = ArrayList<StylePattern>()

        fun add(style: RewriteStyle, vararg cores: String) {
            for (core in cores) {
                val anchored = "^(?:(?:please|alsjeblieft|graag|wil je|kun je|kan je) )?(?:$core)(?: (?:please|alsjeblieft|graag))?$"
                result.add(StylePattern(Regex(anchored), style))
            }
        }

        // Formal
        add(
            RewriteStyle.FORMAL,
            "(?:make|put) $thingEn(?: sound)?(?: in)?(?: a)?\\s+${softEn}formal(?: way| tone| style)?",
            "(?:rewrite|write|say) $thingEn\\s+$softEn(?:formal|formally)",
            "formal", "more formal", "formally",
            "maak $thingNl\\s+${softNl}form(?:eel|eler|ele)",
            "(?:her)?schrijf $thingNl\\s+${softNl}form(?:eel|eler|ele)",
            "formeler", "formeel", "meer formeel",
            "(?:in )?(?:een )?formele (?:stijl|toon)"
        )
        // Casual
        add(
            RewriteStyle.CASUAL,
            "(?:make|put) $thingEn(?: sound)?(?: in)?(?: a)?\\s+$softEn(?:casual|informal)(?: way| tone| style)?",
            "(?:rewrite|write|say) $thingEn\\s+$softEn(?:casual|informal)(?:ly)?",
            "casual", "more casual", "informal", "informally",
            "maak $thingNl\\s+$softNl(?:casual|inform(?:eel|eler|ele))",
            "informeel", "informeler", "meer casual", "meer informeel"
        )
        // Shorter
        add(
            RewriteStyle.SHORTER,
            "(?:make|put) $thingEn\\s+$softEn(?:shorter|short|concise|brief)",
            "shorten $thingEn",
            "shorter", "short", "brief", "concise", "more concise", "be brief", "keep it short",
            "maak $thingNl\\s+$softNl(?:korter|kort)",
            "kort $thingNl in",
            "korter", "kort", "beknopter", "wees kort", "houd het kort"
        )
        // Professional
        add(
            RewriteStyle.PROFESSIONAL,
            "(?:make|put) $thingEn(?: sound)?(?: in)?(?: a)?\\s+$softEn(?:professional|businesslike|business like)(?: way| tone| style)?",
            "(?:rewrite|write|say) $thingEn\\s+$softEn(?:professional|businesslike|business like)(?:ly)?",
            "professional", "more professional", "businesslike", "business like",
            "maak $thingNl\\s+$softNl(?:profession(?:eel|eler|ele)|zakelijk(?:er)?)",
            "professioneel", "professioneler", "zakelijk", "zakelijker", "meer professioneel", "meer zakelijk"
        )
        return result
    }

    fun parse(text: String): VoiceCommand? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null

        val norm = normalize(trimmed)
        if (norm in CANCEL_PHRASES) return VoiceCommand.Cancel

        parseList(trimmed)?.let { return it }
        parseTranslate(trimmed)?.let { return it }
        parseRewrite(norm)?.let { return it }
        return null
    }

    private fun parseList(trimmed: String): VoiceCommand? {
        for (regex in listOf(LIST_EN, LIST_NL)) {
            val match = regex.matchEntire(trimmed) ?: continue
            val rest = match.groupValues[1].trim()
            return if (hasListItems(rest)) {
                VoiceCommand.InlineList(rest)
            } else {
                VoiceCommand.EnterMode(DictationMode.BulletList)
            }
        }
        return null
    }

    private fun parseTranslate(trimmed: String): VoiceCommand? {
        for (regex in listOf(TRANSLATE_EN, TRANSLATE_NL)) {
            val match = regex.matchEntire(trimmed) ?: continue
            val language = Languages.resolve(match.groupValues[1]) ?: continue
            return VoiceCommand.EnterMode(DictationMode.Translate(language))
        }
        return null
    }

    private fun parseRewrite(norm: String): VoiceCommand? {
        for (pattern in REWRITE_PATTERNS) {
            if (pattern.regex.matches(norm)) {
                return VoiceCommand.EnterMode(DictationMode.Rewrite(pattern.style))
            }
        }
        return null
    }

    private fun hasListItems(rest: String): Boolean {
        if (rest.isBlank()) return false
        val withoutFillers = FillerFilter.remove(rest)
        return withoutFillers.any { it.isLetterOrDigit() }
    }

    private fun normalize(text: String): String {
        return text.lowercase()
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}

/** Maps spoken language names (English and Dutch) to English language names. */
object Languages {
    private val NAMES: Map<String, String> = mapOf(
        "chinese" to "Chinese", "chinees" to "Chinese", "mandarin" to "Chinese", "mandarijn" to "Chinese",
        "english" to "English", "engels" to "English",
        "dutch" to "Dutch", "nederlands" to "Dutch", "nederlandse" to "Dutch",
        "german" to "German", "duits" to "German", "duitse" to "German",
        "french" to "French", "frans" to "French", "franse" to "French",
        "spanish" to "Spanish", "spaans" to "Spanish", "spaanse" to "Spanish",
        "italian" to "Italian", "italiaans" to "Italian", "italiaanse" to "Italian",
        "portuguese" to "Portuguese", "portugees" to "Portuguese", "portugese" to "Portuguese",
        "russian" to "Russian", "russisch" to "Russian", "russische" to "Russian",
        "japanese" to "Japanese", "japans" to "Japanese", "japanse" to "Japanese",
        "korean" to "Korean", "koreaans" to "Korean", "koreaanse" to "Korean",
        "arabic" to "Arabic", "arabisch" to "Arabic", "arabische" to "Arabic",
        "turkish" to "Turkish", "turks" to "Turkish", "turkse" to "Turkish",
        "polish" to "Polish", "pools" to "Polish", "poolse" to "Polish",
        "swedish" to "Swedish", "zweeds" to "Swedish", "zweedse" to "Swedish",
        "danish" to "Danish", "deens" to "Danish", "deense" to "Danish",
        "norwegian" to "Norwegian", "noors" to "Norwegian", "noorse" to "Norwegian",
        "finnish" to "Finnish", "fins" to "Finnish", "finse" to "Finnish",
        "greek" to "Greek", "grieks" to "Greek", "griekse" to "Greek",
        "hindi" to "Hindi", "urdu" to "Urdu", "bengali" to "Bengali",
        "ukrainian" to "Ukrainian", "oekraïens" to "Ukrainian", "oekraiens" to "Ukrainian", "oekraïense" to "Ukrainian",
        "czech" to "Czech", "tsjechisch" to "Czech", "tsjechische" to "Czech",
        "romanian" to "Romanian", "roemeens" to "Romanian", "roemeense" to "Romanian",
        "hungarian" to "Hungarian", "hongaars" to "Hungarian", "hongaarse" to "Hungarian",
        "hebrew" to "Hebrew", "hebreeuws" to "Hebrew",
        "indonesian" to "Indonesian", "indonesisch" to "Indonesian",
        "frisian" to "Frisian", "fries" to "Frisian", "friese" to "Frisian",
        "afrikaans" to "Afrikaans",
        "thai" to "Thai", "thais" to "Thai", "thaise" to "Thai",
        "vietnamese" to "Vietnamese", "vietnamees" to "Vietnamese",
        "bulgarian" to "Bulgarian", "bulgaars" to "Bulgarian",
        "croatian" to "Croatian", "kroatisch" to "Croatian",
        "serbian" to "Serbian", "servisch" to "Serbian",
        "slovak" to "Slovak", "slowaaks" to "Slovak",
        "slovenian" to "Slovenian", "sloveens" to "Slovenian",
        "lithuanian" to "Lithuanian", "litouws" to "Lithuanian",
        "latvian" to "Latvian", "lets" to "Latvian",
        "estonian" to "Estonian", "estisch" to "Estonian",
        "persian" to "Persian", "perzisch" to "Persian", "farsi" to "Persian"
    )

    fun resolve(raw: String): String? {
        var s = raw.trim().lowercase()
        s = s.replace(Regex("[,.;:!?]+"), " ").replace(Regex("\\s+"), " ").trim()
        for (suffix in listOf(" please", " alsjeblieft", " graag")) {
            if (s.endsWith(suffix)) s = s.removeSuffix(suffix).trim()
        }
        for (prefix in listOf("the ", "het ", "de ")) {
            if (s.startsWith(prefix)) s = s.removePrefix(prefix).trim()
        }
        for (word in listOf(" language", " taal")) {
            if (s.endsWith(word)) s = s.removeSuffix(word).trim()
        }
        if (s.isEmpty()) return null
        NAMES[s]?.let { return it }
        if (!Regex("[\\p{L}][\\p{L}-]*(?: [\\p{L}][\\p{L}-]*)?").matches(s)) return null
        return s.split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
    }
}
