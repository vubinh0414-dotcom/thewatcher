package com.vubinh.thewatcher

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import kotlin.math.roundToInt

class MainActivity : Activity() {

    private lateinit var preview: EyesView
    private lateinit var enableSwitch: Switch
    private lateinit var autoSwitch: Switch
    private lateinit var solidSwitch: Switch
    private lateinit var permText: TextView
    private var updating = false

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).roundToInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshState()
    }

    private fun refreshState() {
        val p = Prefs.sp(this)
        val can = Settings.canDrawOverlays(this)
        val enabled = p.getBoolean(Prefs.KEY_ENABLED, false) && can
        updating = true
        enableSwitch.isChecked = enabled
        autoSwitch.isChecked = p.getBoolean(Prefs.KEY_AUTOSTART, true)
        solidSwitch.isChecked = p.getBoolean(Prefs.KEY_SOLID, true)
        updating = false
        permText.text = if (can) "Quyền hiển thị trên ứng dụng khác: đã cấp"
        else "Chưa có quyền \"Hiển thị trên ứng dụng khác\". Bật công tắc bên dưới để cấp."
        if (enabled) OverlayService.start(this)
    }

    private fun label(text: String, size: Float = 14f): TextView = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(Color.WHITE)
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(8f), dp(16f), dp(32f))
        }

        // chừa chỗ cho viên thuốc thật ở mép trên màn hình
        root.addView(View(this), LinearLayout.LayoutParams(1, dp(72f)))

        root.addView(label("The Watcher", 26f))
        root.addView(
            label(
                "Chỉnh các thanh bên dưới cho viên thuốc khớp lỗ cam. " +
                        "Viên thuốc thật hiện ở mép trên màn hình, kéo là thấy đổi ngay.", 13f
            ).apply { setPadding(0, dp(4f), 0, dp(8f)) }
        )

        permText = label("", 13f)
        root.addView(permText)

        enableSwitch = Switch(this).apply {
            text = "Bật đôi mắt"
            setTextColor(Color.WHITE)
            setPadding(0, dp(8f), 0, dp(8f))
            setOnCheckedChangeListener { _, checked ->
                if (updating) return@setOnCheckedChangeListener
                val p = Prefs.sp(this@MainActivity)
                if (checked) {
                    if (!Settings.canDrawOverlays(this@MainActivity)) {
                        updating = true
                        isChecked = false
                        updating = false
                        startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:$packageName")
                            )
                        )
                    } else {
                        p.edit().putBoolean(Prefs.KEY_ENABLED, true).apply()
                        OverlayService.start(this@MainActivity)
                    }
                } else {
                    p.edit().putBoolean(Prefs.KEY_ENABLED, false).apply()
                    OverlayService.stop(this@MainActivity)
                }
            }
        }
        root.addView(enableSwitch)

        autoSwitch = Switch(this).apply {
            text = "Tự chạy khi mở máy"
            setTextColor(Color.WHITE)
            setPadding(0, dp(4f), 0, dp(8f))
            setOnCheckedChangeListener { _, checked ->
                if (updating) return@setOnCheckedChangeListener
                Prefs.sp(this@MainActivity).edit()
                    .putBoolean(Prefs.KEY_AUTOSTART, checked).apply()
            }
        }
        root.addView(autoSwitch)

        solidSwitch = Switch(this).apply {
            text = "Đen tuyền (viên thuốc chặn chạm ở vùng nó)"
            setTextColor(Color.WHITE)
            setPadding(0, dp(4f), 0, dp(8f))
            setOnCheckedChangeListener { _, checked ->
                if (updating) return@setOnCheckedChangeListener
                Prefs.sp(this@MainActivity).edit()
                    .putBoolean(Prefs.KEY_SOLID, checked).apply()
            }
        }
        root.addView(solidSwitch)
        root.addView(
            label(
                "Tắt công tắc này thì chạm xuyên qua được, nhưng Android 12+ ép viên thuốc " +
                        "chỉ đục 80% nên màu đen bị xám trên nền sáng.", 12f
            ).apply { setPadding(0, 0, 0, dp(8f)) }
        )

        // khung xem trước đúng kích thước thật
        val holder = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#3A3F4B"))
        }
        preview = EyesView(this)
        holder.addView(preview, previewParams())
        root.addView(
            holder,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(90f)
            ).apply { topMargin = dp(8f); bottomMargin = dp(8f) }
        )

        for (s in Prefs.specs) root.addView(sliderRow(s))

        root.addView(Button(this).apply {
            text = "Về mặc định"
            setOnClickListener {
                val e = Prefs.sp(this@MainActivity).edit()
                for (s in Prefs.specs) e.remove(s.key)
                e.apply()
                recreate()
            }
        })

        return ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#121212"))
            addView(root)
        }
    }

    private fun previewParams(): FrameLayout.LayoutParams {
        val c = Prefs.load(this)
        return FrameLayout.LayoutParams(dp(c.pillW), dp(c.pillH), Gravity.CENTER)
    }

    private fun fmt(s: Spec, v: Float): String {
        val num = if (s.step < 1f) String.format("%.1f", v) else v.roundToInt().toString()
        return "${s.label}: $num${s.unit}"
    }

    private fun sliderRow(s: Spec): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6f), 0, dp(2f))
        }
        val cur = Prefs.sp(this).getFloat(s.key, s.def)
        val tv = label(fmt(s, cur), 14f)
        val sb = SeekBar(this).apply {
            max = ((s.max - s.min) / s.step).roundToInt()
            progress = ((cur - s.min) / s.step).roundToInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = s.min + p * s.step
                    tv.text = fmt(s, v)
                    if (!fromUser) return
                    Prefs.sp(this@MainActivity).edit().putFloat(s.key, v).apply()
                    preview.cfg = Prefs.load(this@MainActivity)
                    preview.layoutParams = previewParams()
                }

                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        }
        box.addView(tv)
        box.addView(sb)
        return box
    }
}
