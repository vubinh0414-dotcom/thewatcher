package com.vubinh.thewatcher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.Surface
import android.view.View
import android.view.WindowManager

class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private var view: EyesView? = null
    private var lp: WindowManager.LayoutParams? = null

    private val prefListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> applyConfig() }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) {}
        override fun onDisplayChanged(displayId: Int) {
            updateVisibility()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val cfg = Prefs.load(this)
        val d = resources.displayMetrics.density

        val params = WindowManager.LayoutParams(
            (cfg.pillW * d).toInt(),
            (cfg.pillH * d).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        params.layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        params.x = (cfg.offX * d).toInt()
        params.y = (cfg.top * d).toInt()
        lp = params

        val v = EyesView(this)
        v.cfg = cfg
        view = v
        try {
            wm.addView(v, params)
        } catch (e: Exception) {
            stopSelf()
            return
        }

        Prefs.sp(this).registerOnSharedPreferenceChangeListener(prefListener)
        (getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
            .registerDisplayListener(displayListener, null)
        updateVisibility()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        try {
            Prefs.sp(this).unregisterOnSharedPreferenceChangeListener(prefListener)
            (getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
                .unregisterDisplayListener(displayListener)
        } catch (_: Exception) {
        }
        view?.let {
            try {
                wm.removeView(it)
            } catch (_: Exception) {
            }
        }
        view = null
        super.onDestroy()
    }

    private fun applyConfig() {
        val v = view ?: return
        val params = lp ?: return
        val cfg = Prefs.load(this)
        val d = resources.displayMetrics.density
        params.width = (cfg.pillW * d).toInt()
        params.height = (cfg.pillH * d).toInt()
        params.x = (cfg.offX * d).toInt()
        params.y = (cfg.top * d).toInt()
        v.cfg = cfg
        try {
            wm.updateViewLayout(v, params)
        } catch (_: Exception) {
        }
    }

    /** Chỉ hiện khi máy để dọc (xoay ngang thì lỗ cam không còn ở giữa trên). */
    @Suppress("DEPRECATION")
    private fun updateVisibility() {
        val v = view ?: return
        val rot = wm.defaultDisplay.rotation
        v.visibility = if (rot == Surface.ROTATION_0) View.VISIBLE else View.INVISIBLE
    }

    private fun startAsForeground() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL, "The Watcher", NotificationManager.IMPORTANCE_MIN
        )
        nm.createNotificationChannel(ch)
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("The Watcher đang nhìn mày")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    companion object {
        private const val CHANNEL = "watcher"

        fun start(ctx: Context) {
            ctx.startForegroundService(Intent(ctx, OverlayService::class.java))
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, OverlayService::class.java))
        }
    }
}
