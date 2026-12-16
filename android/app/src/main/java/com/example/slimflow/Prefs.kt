package com.example.slimflow

import android.content.Context
import android.content.SharedPreferences

/** Small settings store. All values stay in the app's private shared_prefs file. */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("slimflow", Context.MODE_PRIVATE)

    var apiKey: String
        get() = sp.getString("api_key", "") ?: ""
        set(v) { sp.edit().putString("api_key", v.trim()).apply() }

    /** "nl", "en" or "auto". */
    var language: String
        get() = sp.getString("language", "auto") ?: "auto"
        set(v) { sp.edit().putString("language", v).apply() }

    /** Bubble scale: 0.8x .. 1.3x. */
    var bubbleScale: Float
        get() = sp.getFloat("bubble_scale", 1.0f)
        set(v) { sp.edit().putFloat("bubble_scale", v.coerceIn(0.8f, 1.3f)).apply() }

    /** Bubble position in pixels. -1 means "use the default position". */
    var bubbleX: Int
        get() = sp.getInt("bubble_x", -1)
        set(v) { sp.edit().putInt("bubble_x", v).apply() }

    var bubbleY: Int
        get() = sp.getInt("bubble_y", -1)
        set(v) { sp.edit().putInt("bubble_y", v).apply() }

    var startOnBoot: Boolean
        get() = sp.getBoolean("start_on_boot", false)
        set(v) { sp.edit().putBoolean("start_on_boot", v).apply() }

    /** Clean dictation with the Groq chat model. On by default. */
    var cleanDictation: Boolean
        get() = sp.getBoolean("clean_dictation", true)
        set(v) { sp.edit().putBoolean("clean_dictation", v).apply() }

    fun resetBubblePosition() {
        sp.edit().putInt("bubble_x", -1).putInt("bubble_y", -1).apply()
    }

    fun register(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        sp.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregister(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        sp.unregisterOnSharedPreferenceChangeListener(listener)
    }
}
