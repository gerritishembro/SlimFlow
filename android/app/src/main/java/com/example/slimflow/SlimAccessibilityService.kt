package com.example.slimflow

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Types dictated text into the focused text field of the app in front.
 * It acts only when the overlay service calls injectText().
 */
class SlimAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile var instance: SlimAccessibilityService? = null
            private set

        fun isEnabled(context: Context): Boolean {
            val expected = ComponentName(context, SlimAccessibilityService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val accOn = try {
                Settings.Secure.getInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED)
            } catch (_: Exception) {
                0
            }
            if (accOn != 1) return false
            return enabled.split(':').any {
                val cn = ComponentName.unflattenFromString(it.trim())
                cn != null && cn.packageName == expected.packageName && cn.className == expected.className
            }
        }
    }

    sealed class InjectResult {
        object Ok : InjectResult()
        object NoField : InjectResult()
        object PasswordField : InjectResult()
        object Failed : InjectResult()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Not used. SlimFlow only looks at the focused field when a dictation is ready.
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    fun injectText(text: String): InjectResult {
        val root = rootInActiveWindow ?: return tryPaste(text, null)
        var node = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (node == null) node = findEditable(root, 0)
        if (node == null) return InjectResult.NoField
        if (node.isPassword) return InjectResult.PasswordField

        // Preferred: ACTION_SET_TEXT at the cursor. No clipboard, keeps the existing text.
        val editable = node.isEditable ||
            (node.className?.toString()?.contains("EditText") == true)
        if (editable) {
            val cur = node.text?.toString() ?: ""
            val selStart = node.textSelectionStart
            val selEnd = node.textSelectionEnd
            val start = if (selStart in 0..cur.length) selStart else cur.length
            val end = if (selEnd in start..cur.length) selEnd else start
            val newText = cur.substring(0, start) + text + cur.substring(end)
            val newCursor = start + text.length
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, newCursor)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, newCursor)
            }
            if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return InjectResult.Ok
        }

        // Fallback: clipboard + paste at the cursor, for fields that reject ACTION_SET_TEXT.
        return tryPaste(text, node)
    }

    private fun tryPaste(text: String, node: AccessibilityNodeInfo?): InjectResult {
        val target = node
            ?: rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: rootInActiveWindow?.let { findEditable(it, 0) }
            ?: return InjectResult.NoField
        if (target.isPassword) return InjectResult.PasswordField
        return try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("SlimFlow", text))
            target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            if (target.performAction(AccessibilityNodeInfo.ACTION_PASTE)) InjectResult.Ok else InjectResult.Failed
        } catch (e: Exception) {
            InjectResult.Failed
        }
    }

    private fun findEditable(node: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
        if (depth > 25) return null
        if (node.isEditable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findEditable(child, depth + 1)
            if (found != null) return found
        }
        return null
    }
}
