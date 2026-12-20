package com.vubinh.thewatcher

import android.content.Context
import android.content.SharedPreferences

data class Spec(
    val key: String,
    val label: String,
    val min: Float,
    val max: Float,
    val step: Float,
    val def: Float,
    val unit: String
)

data class EyeConfig(
    val pillW: Float,      // dp
    val pillH: Float,      // dp
    val top: Float,        // dp, từ mép trên màn hình tới đỉnh viên thuốc
    val offX: Float,       // dp, lệch ngang so với giữa màn hình
    val eyeScale: Float,   // % so với độ dày viên thuốc
    val eyeAspect: Float,  // % (ngang / cao)
    val margin: Float,     // dp, mắt cách đầu viên thuốc
    val pupil: Float,      // % so với chiều cao mắt
    val range: Float,      // % biên độ liếc
    val speed: Float,      // %
    val squint: Float,     // % mức nheo tối đa
    val squintFreq: Float, // % tần suất nheo
    val theme: Int         // 0 không, 1 Tết, 2 Noel, 3 Trung thu, 4 Halloween
)

object Prefs {
    const val NAME = "watcher"
    const val KEY_ENABLED = "enabled"
    const val KEY_AUTOSTART = "autostart"
    const val KEY_THEME = "theme"
    const val KEY_NIGHT = "night"

    val specs = listOf(
        Spec("pillW", "Bề ngang viên thuốc", 40f, 320f, 1f, 120f, "dp"),
        Spec("pillH", "Độ dày viên thuốc", 12f, 70f, 0.5f, 26f, "dp"),
        Spec("top", "Cách mép trên màn hình", -10f, 80f, 0.5f, 6f, "dp"),
        Spec("offX", "Lệch ngang (trái - / phải +)", -150f, 150f, 0.5f, 0f, "dp"),
        Spec("eyeScale", "Cỡ mắt so với độ dày", 50f, 100f, 1f, 66f, "%"),
        Spec("eyeAspect", "Độ bầu của mắt (ngang/cao)", 90f, 170f, 1f, 108f, "%"),
        Spec("margin", "Mắt cách đầu viên thuốc", 0f, 30f, 0.5f, 5f, "dp"),
        Spec("pupil", "Cỡ con ngươi", 35f, 80f, 1f, 56f, "%"),
        Spec("range", "Biên độ liếc", 40f, 100f, 1f, 95f, "%"),
        Spec("speed", "Tốc độ", 50f, 200f, 5f, 100f, "%"),
        Spec("squint", "Độ nheo", 0f, 60f, 1f, 28f, "%"),
        Spec("squintFreq", "Tần suất nheo", 0f, 100f, 1f, 50f, "%")
    )

    fun sp(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun load(ctx: Context): EyeConfig {
        val p = sp(ctx)
        fun g(k: String): Float = p.getFloat(k, specs.first { it.key == k }.def)
        return EyeConfig(
            g("pillW"), g("pillH"), g("top"), g("offX"),
            g("eyeScale"), g("eyeAspect"), g("margin"),
            g("pupil"), g("range"), g("speed"), g("squint"), g("squintFreq"),
            p.getInt(KEY_THEME, 0)
        )
    }
}
