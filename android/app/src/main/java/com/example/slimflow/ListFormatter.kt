package com.example.slimflow

/** Removes filler words from spoken text. Used for list items. */
object FillerFilter {
    private val MULTI = listOf("you know", "sort of", "kind of", "zeg maar", "je weet wel")
    private val SINGLE = listOf("uh", "uhm", "um", "uhh", "umm", "ehm", "eh", "like", "nou")

    fun remove(text: String): String {
        var s = " " + text.trim() + " "
        for (phrase in MULTI) {
            s = Regex("(?i)(?<=[\\s,;:])" + Regex.escape(phrase) + "[,;:]?(?=[\\s,.;:!?])").replace(s, " ")
        }
        for (word in SINGLE) {
            s = Regex("(?i)(?<=[\\s,;:])" + Regex.escape(word) + "[,;:]?(?=[\\s,.;:!?])").replace(s, " ")
        }
        return cleanSpacing(s)
    }

    private fun cleanSpacing(input: String): String {
        var s = input.replace(Regex("\\s+"), " ")
        s = s.replace(Regex("\\s+([,.;:!?])")) { m -> m.groupValues[1] }
        s = s.replace(Regex("([,;:])(?:\\s*[,;:])+")) { m -> m.groupValues[1] }
        s = s.replace(Regex("^[\\s,;:.!?-]+"), "")
        s = s.replace(Regex("[\\s]+"), " ")
        return s.trim().trim(',', ';', ':', '-').trim()
    }
}

/** Turns a spoken list into one bullet per line. */
object ListFormatter {
    fun format(itemsText: String, cleanFillers: Boolean): String {
        val source = if (cleanFillers) FillerFilter.remove(itemsText) else itemsText
        val items = splitItems(source)
            .map { cleanEdges(it) }
            .filter { item -> item.any { it.isLetterOrDigit() } }
            .map { capitalizeFirst(it) }
        return items.joinToString("\n") { item -> "- $item" }
    }

    fun splitItems(text: String): List<String> {
        val t = text.trim().trim(':', ',', ';', '-', '–', '.').trim()
        if (t.isEmpty()) return emptyList()
        val hasStrongSeparators = t.contains('\n') || t.contains(',') || t.contains(';')
        if (hasStrongSeparators) {
            return t.split(Regex("[,;\\n]+"))
                .flatMap { chunk -> chunk.split(Regex("\\s+(?:and|en)\\s+", RegexOption.IGNORE_CASE)) }
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }
        return t.split(Regex("\\s+")).filter { word ->
            word.isNotEmpty() && !word.equals("and", ignoreCase = true) && !word.equals("en", ignoreCase = true)
        }
    }

    private fun cleanEdges(raw: String): String {
        var s = raw.trim().trim(':', ',', ';', '.', '-', '–', '(', ')').trim()
        if (s.startsWith("- ")) s = s.removePrefix("- ").trim()
        return s.replace(Regex("\\s+"), " ")
    }

    private fun capitalizeFirst(s: String): String {
        if (s.isEmpty()) return s
        return s.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.uppercaseChar() else ch }
    }
}
