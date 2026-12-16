package com.example.slimflow

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = Prefs(context)
        if (!prefs.startOnBoot) return
        if (!Settings.canDrawOverlays(context)) return
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        try {
            BubbleService.start(context)
        } catch (_: Exception) {
            // Some Android versions block a microphone foreground service at boot.
            // The user can open SlimFlow and tap "Show floating bubble".
        }
    }
}
