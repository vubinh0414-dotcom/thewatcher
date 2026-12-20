package com.vubinh.thewatcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Gravity
import android.view.Surface
import android.view.View
import android.view.WindowManager

/**
 * Quản lý cửa sổ overlay chứa EyesView (TYPE_APPLICATION_OVERLAY).
 *
 * Cửa sổ không dùng FLAG_NOT_TOUCHABLE: Android 12+ ép độ đục tối đa 0.8 cho overlay có cờ đó,
 * làm màu đen bị xám. Đổi lại cửa sổ chặn chạm ở đúng vùng của nó.
 */
class OverlayController(private val ctx: Context, private val type: Int) {

    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: EyesView? = null
    private var lp: WindowManager.LayoutParams? = null
    private var listening = false

    private val prefListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> applyConfig() }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) {}
        override fun onDisplayChanged(displayId: Int) {
            updateVisibility()
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            heal()
        }
    }

    private fun flags(): Int =
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

    /** Cỡ + vị trí cửa sổ: viên thuốc cộng thêm chỗ cho đồ trang trí của theme. */
    private fun applyGeometry(p: WindowManager.LayoutParams, cfg: EyeConfig) {
        val d = ctx.resources.displayMetrics.density
        val ph = cfg.pillH * d
        val spec = Themes.get(cfg.theme)
        p.width = (cfg.pillW * d + (spec.padL + spec.padR) * ph).toInt()
        p.height = (ph * (1f + spec.padT + spec.padB)).toInt()
        // cửa sổ căn giữa ngang; bù lệch để viên thuốc vẫn nằm đúng tâm
        p.x = (cfg.offX * d + (spec.padR - spec.padL) / 2f * ph).toInt()
        p.y = (cfg.top * d - spec.padT * ph).toInt()
    }

    fun show(): Boolean {
        if (view != null) return true
        val cfg = Prefs.load(ctx)

        val params = WindowManager.LayoutParams(
            1, 1,
            type,
            flags(),
            PixelFormat.TRANSLUCENT
        )
        params.alpha = 1f
        params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        params.layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        applyGeometry(params, cfg)
        lp = params

        val v = EyesView(ctx)
        v.cfg = cfg
        try {
            wm.addView(v, params)
        } catch (e: Exception) {
            return false
        }
        view = v

        if (!listening) {
            listening = true
            Prefs.sp(ctx).registerOnSharedPreferenceChangeListener(prefListener)
            (ctx.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
                .registerDisplayListener(displayListener, null)
            val f = IntentFilter()
            f.addAction(Intent.ACTION_SCREEN_ON)
            f.addAction(Intent.ACTION_USER_PRESENT)
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(screenReceiver, f, Context.RECEIVER_NOT_EXPORTED)
            } else {
                ctx.registerReceiver(screenReceiver, f)
            }
        }
        updateVisibility()
        return true
    }

    fun hide() {
        if (listening) {
            listening = false
            try {
                Prefs.sp(ctx).unregisterOnSharedPreferenceChangeListener(prefListener)
                (ctx.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
                    .unregisterDisplayListener(displayListener)
                ctx.unregisterReceiver(screenReceiver)
            } catch (_: Exception) {
            }
        }
        view?.let {
            try {
                wm.removeViewImmediate(it)
            } catch (_: Exception) {
            }
        }
        view = null
    }

    private fun applyConfig() {
        val v = view ?: return
        val params = lp ?: return
        val cfg = Prefs.load(ctx)
        applyGeometry(params, cfg)
        v.cfg = cfg
        try {
            wm.updateViewLayout(v, params)
        } catch (_: Exception) {
        }
    }

    /** Gắn lại cửa sổ khi bật màn hình / mở khóa, phòng khi hệ thống làm nó đơ. */
    private fun heal() {
        val v = view ?: return
        val params = lp ?: return
        try {
            wm.removeViewImmediate(v)
        } catch (_: Exception) {
        }
        try {
            wm.addView(v, params)
        } catch (_: Exception) {
        }
        updateVisibility()
    }

    /** Chỉ hiện khi máy để dọc (xoay ngang thì lỗ cam không còn ở giữa trên). */
    @Suppress("DEPRECATION")
    private fun updateVisibility() {
        val v = view ?: return
        val rot = wm.defaultDisplay.rotation
        v.visibility = if (rot == Surface.ROTATION_0) View.VISIBLE else View.INVISIBLE
    }
}
