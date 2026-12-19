package com.vubinh.thewatcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        try {
            val p = Prefs.sp(context)
            if (p.getBoolean(Prefs.KEY_ENABLED, false) &&
                p.getBoolean(Prefs.KEY_AUTOSTART, true) &&
                Settings.canDrawOverlays(context)
            ) {
                OverlayService.start(context)
            }
        } catch (_: Exception) {
        }
    }
}
