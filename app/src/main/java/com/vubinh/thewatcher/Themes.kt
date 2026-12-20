package com.vubinh.thewatcher

/** File này được sinh tự động từ gen_themes.py. */
data class Deco(
    val res: Int,
    val anchor: Int,     // 0 tâm đầu trái, 1 tâm đầu phải, 2 tâm mắt phải
    val dx: Float,       // lệch so với anchor, đơn vị = độ dày viên thuốc
    val dy: Float,
    val widthPh: Float,  // bề ngang hình, đơn vị = độ dày viên thuốc
    val fx: Float,       // điểm xoay/đặt trong hình (0..1)
    val fy: Float,
    val rot: Float,      // độ, chiều kim đồng hồ
    val behind: Boolean  // vẽ sau viên thuốc
)

data class ThemeSpec(
    val name: String,
    val decos: List<Deco>,
    val padL: Float,     // chừa chỗ quanh viên thuốc, đơn vị = độ dày
    val padT: Float,
    val padR: Float,
    val padB: Float
)

object Themes {
    val list: List<ThemeSpec> = listOf(
        ThemeSpec("Không", emptyList(), 0.0f, 0.0f, 0.0f, 0.0f),
        ThemeSpec("Tết", listOf(
            Deco(R.drawable.deco_mai, 0, -0.15f, -0.05f, 2.2f, 0.97f, 0.2f, 0f, true),
            Deco(R.drawable.deco_dao, 1, 0.15f, -0.05f, 2.2f, 0.03f, 0.2f, 0f, true)
        ), 1.86f, 0.0f, 1.86f, 0.41f),
        ThemeSpec("Noel", listOf(
            Deco(R.drawable.deco_santa, 2, 0.15f, -0.14f, 1.35f, 0.46f, 0.9f, 40f, false)
        ), 0.0f, 0.86f, 0.86f, 0.0f),
        ThemeSpec("Trung thu", listOf(
            Deco(R.drawable.deco_star, 1, 0.75f, -0.3f, 1.7f, 0.5f, 0.5f, 35f, true)
        ), 0.0f, 1.06f, 1.51f, 0.46f),
        ThemeSpec("Halloween", listOf(
            Deco(R.drawable.deco_witch, 2, 0.05f, -0.1f, 1.5f, 0.5f, 0.84f, 22f, false)
        ), 0.0f, 1.01f, 0.7f, 0.0f)
    )

    fun get(i: Int): ThemeSpec = list[i.coerceIn(0, list.size - 1)]
}
