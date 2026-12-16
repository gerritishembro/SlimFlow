package com.example.slimflow

/** Styles for rewrite mode. */
enum class RewriteStyle(val label: String) {
    FORMAL("Formal"),
    CASUAL("Casual"),
    SHORTER("Shorter"),
    PROFESSIONAL("Professional")
}

/** The active dictation mode. Normal types the dictation as usual. */
sealed class DictationMode {
    abstract val label: String?
    val isActive: Boolean get() = label != null

    object Normal : DictationMode() {
        override val label: String? = null
    }

    /** Waiting for items to format as a bullet list. */
    object BulletList : DictationMode() {
        override val label: String = "List"
    }

    /** The next sentence is translated to [language]. */
    data class Translate(val language: String) : DictationMode() {
        override val label: String = "Translate: $language"
    }

    /** The next sentence is rewritten in [style]. */
    data class Rewrite(val style: RewriteStyle) : DictationMode() {
        override val label: String = style.label
    }
}

/** Holds the active mode. One worker thread changes it; the UI thread reads it. */
class ModeController {
    @Volatile
    var mode: DictationMode = DictationMode.Normal
        private set

    fun set(newMode: DictationMode) {
        mode = newMode
    }

    fun reset() {
        mode = DictationMode.Normal
    }
}

/** App-wide mode state, shared by the bubble and the test box. */
object AppModes {
    val controller = ModeController()
}
