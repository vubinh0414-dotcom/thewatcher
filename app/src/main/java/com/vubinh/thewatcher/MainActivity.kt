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
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import kotlin.math.roundToInt

class MainActivity : Activity() {

    private lateinit var preview: EyesView
    private lateinit var enableSwitch: Switch
    private lateinit var autoSwitch: Switch
    private lateinit var nightSwitch: Switch
    private lateinit var permText: TextView
    private var updating = false

    private val barColor = Color.parseColor("#C9CCD3")

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).roundToInt()

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // status bar xám để viên thuốc đen nổi lên, không dính vào nền
        window.statusBarColor = barColor
        window.decorView.systemUiVisibility =
            window.decorView.systemUiVisibility or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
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
        nightSwitch.isChecked = p.getBoolean(Prefs.KEY_NIGHT, true)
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

    private fun prefSwitch(text: String, key: String): Switch = Switch(this).apply {
        this.text = text
        setTextColor(Color.WHITE)
        setPadding(0, dp(4f), 0, dp(8f))
        setOnCheckedChangeListener { _, checked ->
            if (updating) return@setOnCheckedChangeListener
            Prefs.sp(this@MainActivity).edit().putBoolean(key, checked).apply()
        }
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(8f), dp(16f), dp(32f))
        }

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

        autoSwitch = prefSwitch("Tự chạy khi mở máy", Prefs.KEY_AUTOSTART)
        root.addView(autoSwitch)

        nightSwitch = prefSwitch("Buồn ngủ từ 21h đến 7h", Prefs.KEY_NIGHT)
        root.addView(nightSwitch)

        root.addView(label("Theme", 14f).apply { setPadding(0, dp(4f), 0, 0) })
        val names = Themes.list.map { it.name }
        root.addView(Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity, android.R.layout.simple_spinner_item, names
            ).also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
            setSelection(Prefs.sp(this@MainActivity).getInt(Prefs.KEY_THEME, 0))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?, v: View?, position: Int, id: Long
                ) {
                    val p = Prefs.sp(this@MainActivity)
                    if (p.getInt(Prefs.KEY_THEME, 0) != position) {
                        p.edit().putInt(Prefs.KEY_THEME, position).apply()
                        preview.cfg = Prefs.load(this@MainActivity)
                        preview.layoutParams = previewParams()
                    }
                }

                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        })

        // khung xem trước đúng kích thước thật (chạm vào để thử biểu cảm)
        val holder = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#3A3F4B"))
        }
        preview = EyesView(this)
        holder.addView(preview, previewParams())
        root.addView(
            holder,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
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

        val scroll = ScrollView(this).apply { addView(root) }

        // dải xám cố định ở trên cùng, chừa chỗ cho viên thuốc thật (kể cả khi nó thòi miệng xuống)
        val strip = View(this).apply { setBackgroundColor(barColor) }

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#121212"))
            addView(strip, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(72f)))
            addView(scroll, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        }
    }

    private fun previewParams(): FrameLayout.LayoutParams {
        val c = Prefs.load(this)
        val spec = Themes.get(c.theme)
        val ph = dp(c.pillH).toFloat()
        val w = (dp(c.pillW) + (spec.padL + spec.padR) * ph).toInt()
        val h = (ph * (1f + spec.padT + spec.padB)).toInt()
        val lp = FrameLayout.LayoutParams(w, h, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        lp.topMargin = dp(8f)
        lp.bottomMargin = dp(8f)
        // bù lệch để viên thuốc nằm giữa khung
        val shift = ((spec.padR - spec.padL) * ph).toInt()
        if (shift >= 0) lp.leftMargin = shift else lp.rightMargin = -shift
        return lp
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
