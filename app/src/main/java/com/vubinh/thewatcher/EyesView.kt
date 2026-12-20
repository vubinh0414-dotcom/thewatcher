package com.vubinh.thewatcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.View
import java.util.Calendar
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Viên thuốc đen + 2 con mắt vẽ tay. Con ngươi đảo ngẫu nhiên, thỉnh thoảng nheo.
 * Từ 21h đến 7h: mắt buồn ngủ, chuyển động chậm một nửa.
 * Theme (Tết, Noel, Trung thu, Halloween) vẽ thêm đồ trang trí quanh viên thuốc.
 */
class EyesView(ctx: Context) : View(ctx) {

    var cfg: EyeConfig = Prefs.load(ctx)
        set(value) {
            field = value
            invalidate()
        }

    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val lidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }

    private val blobL = makeBlob(11)
    private val blobR = makeBlob(27)
    private val tmp = Path()
    private val lid = Path()
    private val pillClip = Path()
    private val oval = RectF()
    private val m = Matrix()
    private val rnd = Random()
    private val decoCache = HashMap<Int, Drawable?>()

    // --- trạng thái đảo mắt ---
    private var gx = 0f
    private var gy = 0f
    private var fromX = 0f
    private var fromY = 0f
    private var toX = 0f
    private var toY = 0f
    private var moveStart = 0L
    private var moveDur = 1L
    private var nextMove = 0L

    // --- nheo / chớp ---
    private var sqStart = -1L
    private var sqUp = 150L
    private var sqHold = 500L
    private var sqDown = 220L
    private var sqNext = 0L
    private var sqCur = 0f
    private var inited = false

    // --- biểu cảm (bình thường / buồn ngủ) ---
    // mỗi dòng: mí trên đóng, độ nghiêng mí, mí dưới nâng, lệch nhìn x, lệch nhìn y,
    // trọng số lệch nhìn, hệ số cỡ con ngươi
    private val tbl = arrayOf(
        floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 1f),                         // 0 bình thường
        floatArrayOf(0.46f, -0.10f, 0.04f, -0.20f, 0.10f, 0.5f, 1.0f)     // 1 buồn ngủ
    )
    private val cur = FloatArray(7).also { it[6] = 1f }
    private var night = false
    private var lastNightCheck = -100000L
    private var lastTick = 0L

    private fun smooth(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    private fun rr(a: Float, b: Float): Float = a + rnd.nextFloat() * (b - a)

    private fun spd(): Float =
        max(0.2f, cfg.speed / 100f) * (if (night) 0.5f else 1f)

    /** Hình lòng trắng chuẩn hóa (nửa rộng = 1, nửa cao = 1), hơi méo như vẽ tay. */
    private fun makeBlob(seed: Long): Path {
        val r = Random(seed)
        val n = 40
        val p1 = r.nextFloat() * 6.2832f
        val p2 = r.nextFloat() * 6.2832f
        val p3 = r.nextFloat() * 6.2832f
        val ex = 2.1f
        val xs = FloatArray(n)
        val ys = FloatArray(n)
        for (i in 0 until n) {
            val t = (2.0 * PI * i / n).toFloat()
            val c = cos(t)
            val s = sin(t)
            val x = (if (c < 0) -1f else 1f) * abs(c).pow(2f / ex)
            val y = (if (s < 0) -1f else 1f) * abs(s).pow(2f / ex)
            val k = (1f + 0.045f * sin(2f * t + p1) + 0.03f * sin(3f * t + p2) +
                    0.012f * sin(5f * t + p3)) / 1.03f
            xs[i] = x * k
            ys[i] = y * k
        }
        val path = Path()
        path.moveTo((xs[n - 1] + xs[0]) / 2f, (ys[n - 1] + ys[0]) / 2f)
        for (i in 0 until n) {
            val j = (i + 1) % n
            path.quadTo(xs[i], ys[i], (xs[i] + xs[j]) / 2f, (ys[i] + ys[j]) / 2f)
        }
        path.close()
        return path
    }

    private fun checkNight(now: Long) {
        if (now - lastNightCheck < 1000L) return
        lastNightCheck = now
        val on = Prefs.sp(context).getBoolean(Prefs.KEY_NIGHT, true)
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val n = on && (h >= 21 || h < 7)
        if (n != night) {
            night = n
            if (sqStart < 0) scheduleSquint(now)
        }
    }

    private fun pickTarget(now: Long) {
        val sp = spd()
        fromX = gx
        fromY = gy
        if (rnd.nextFloat() < 0.3f) {
            toX = gx + rr(-0.3f, 0.3f)
            toY = gy + rr(-0.3f, 0.3f)
        } else {
            val ang = rr(0f, 6.2832f)
            val rad = rr(0.45f, 1f)
            toX = cos(ang) * rad
            toY = sin(ang) * rad
        }
        val len = sqrt(toX * toX + toY * toY)
        if (len > 1f) {
            toX /= len
            toY /= len
        }
        moveStart = now
        moveDur = (rr(170f, 300f) / sp).toLong().coerceAtLeast(60L)
        val hold = (rr(600f, 2000f) / sp).toLong()
        nextMove = now + moveDur + hold
    }

    private fun scheduleSquint(now: Long) {
        if (night) {
            sqNext = now + (rr(4000f, 9000f) / spd()).toLong()
            return
        }
        val f = cfg.squintFreq / 100f
        if (f <= 0.001f || cfg.squint <= 0.5f) {
            sqNext = Long.MAX_VALUE
            return
        }
        val avg = (12000f - 9500f * f) / spd()
        sqNext = now + (avg * rr(0.6f, 1.4f)).toLong()
    }

    /** Trả về true nếu đang có chuyển động cần vẽ liên tục. */
    private fun update(now: Long): Boolean {
        if (!inited) {
            inited = true
            nextMove = now + 600
            moveStart = now
            moveDur = 1
            checkNight(now)
            scheduleSquint(now)
        }
        checkNight(now)

        if (now >= nextMove) pickTarget(now)
        val p = ((now - moveStart).toFloat() / moveDur.toFloat()).coerceIn(0f, 1f)
        val e = smooth(p)
        gx = fromX + (toX - fromX) * e
        gy = fromY + (toY - fromY) * e

        if (sqStart < 0 && now >= sqNext) {
            val sp = spd()
            sqStart = now
            if (night) {
                sqUp = (rr(450f, 650f) / sp).toLong().coerceAtLeast(40L)
                sqHold = (rr(500f, 1300f) / sp).toLong()
                sqDown = (rr(600f, 900f) / sp).toLong().coerceAtLeast(40L)
            } else {
                sqUp = (rr(120f, 180f) / sp).toLong().coerceAtLeast(40L)
                sqHold = (rr(350f, 900f) / sp).toLong()
                sqDown = (rr(180f, 280f) / sp).toLong().coerceAtLeast(40L)
            }
        }

        // biểu cảm: chuyển mượt về đích
        val dt = if (lastTick == 0L) 16L else (now - lastTick).coerceIn(1L, 100L)
        lastTick = now
        val tg = tbl[if (night) 1 else 0]
        val k = 1f - exp(-dt / 140f)
        var settling = false
        for (i in 0 until 7) {
            cur[i] += (tg[i] - cur[i]) * k
            if (abs(tg[i] - cur[i]) > 0.003f) settling = true
        }

        return p < 1f || sqStart >= 0 || settling
    }

    private fun squintValue(now: Long): Float {
        if (sqStart < 0) return 0f
        val t = now - sqStart
        return when {
            t < sqUp -> smooth(t.toFloat() / sqUp)
            t < sqUp + sqHold -> 1f
            t < sqUp + sqHold + sqDown -> 1f - smooth((t - sqUp - sqHold).toFloat() / sqDown)
            else -> {
                sqStart = -1
                scheduleSquint(now)
                0f
            }
        }
    }

    // Bộ đếm nhịp độc lập với onDraw: dù Android bỏ qua vài lần vẽ (overlay bị ẩn khi vào
    // Cài đặt, tắt màn hình...) thì vòng lặp này vẫn sống và tự vẽ lại khi hiện trở lại.
    private val ticker = object : Runnable {
        override fun run() {
            val now = SystemClock.uptimeMillis()
            val animating = update(now)
            sqCur = squintValue(now)
            invalidate()
            val delay = if (animating) {
                16L
            } else {
                (min(nextMove, sqNext) - now).coerceIn(16L, 250L)
            }
            postDelayed(this, delay)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        removeCallbacks(ticker)
        post(ticker)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) {
            removeCallbacks(ticker)
            post(ticker)
        }
    }

    override fun onDraw(c: Canvas) {
        val d = resources.displayMetrics.density
        val ph = cfg.pillH * d
        val w = cfg.pillW * d
        if (w <= 0f || ph <= 0f) return
        val spec = Themes.get(cfg.theme)

        val blink = if (night) sqCur else 0f
        val whiteSq = if (night) 0f else sqCur

        val margin = cfg.margin * d
        var eh = ph * cfg.eyeScale / 100f
        var ew = eh * cfg.eyeAspect / 100f
        val maxW = (w - 2f * margin) / 2f - 1f
        if (maxW > 0f && ew > maxW) {
            val k = maxW / ew
            ew *= k
            eh *= k
        }
        val cy = ph / 2f
        val sq = 1f - cfg.squint / 100f * whiteSq
        val cxL = margin + ew / 2f
        val cxR = w - margin - ew / 2f

        c.save()
        // chừa chỗ cho đồ trang trí quanh viên thuốc
        c.translate(spec.padL * ph, spec.padT * ph)

        drawDecos(c, spec, true, w, ph, cxR)
        c.drawRoundRect(0f, 0f, w, ph, ph / 2f, ph / 2f, pillPaint)

        // cắt theo hình viên thuốc để mí đen không lòi góc ra ngoài
        pillClip.reset()
        oval.set(0f, 0f, w, ph)
        pillClip.addRoundRect(oval, ph / 2f, ph / 2f, Path.Direction.CW)
        c.save()
        c.clipPath(pillClip)
        drawEye(c, blobL, cxL, cy, ew, eh, sq, 1f, blink)
        drawEye(c, blobR, cxR, cy, ew, eh, sq, -1f, blink)
        c.restore()

        drawDecos(c, spec, false, w, ph, cxR)
        c.restore()
    }

    private fun drawDecos(
        c: Canvas, spec: ThemeSpec, behind: Boolean,
        w: Float, ph: Float, eyeCx: Float
    ) {
        for (dc in spec.decos) {
            if (dc.behind != behind) continue
            val dr = decoCache.getOrPut(dc.res) { context.getDrawable(dc.res) } ?: continue
            val iw = dr.intrinsicWidth.toFloat()
            val ih = dr.intrinsicHeight.toFloat()
            if (iw <= 0f || ih <= 0f) continue
            val wp = dc.widthPh * ph
            val hp = wp * ih / iw
            val ax = when (dc.anchor) {
                0 -> ph / 2f
                1 -> w - ph / 2f
                else -> eyeCx
            }
            val tx = ax + dc.dx * ph
            val ty = ph / 2f + dc.dy * ph
            c.save()
            c.translate(tx, ty)
            c.rotate(dc.rot)
            c.translate(-dc.fx * wp, -dc.fy * hp)
            dr.setBounds(0, 0, wp.toInt(), hp.toInt())
            dr.draw(c)
            c.restore()
        }
    }

    private fun drawEye(
        c: Canvas, blob: Path,
        cx: Float, cy: Float, ew: Float, eh: Float, sq: Float,
        sign: Float, blink: Float
    ) {
        val halfW = ew / 2f
        val halfH = eh / 2f * sq
        m.reset()
        m.setScale(halfW, halfH)
        m.postTranslate(cx, cy)
        blob.transform(m, tmp)
        c.drawPath(tmp, whitePaint)

        val pr = eh * cfg.pupil / 200f * cur[6]
        val mx = max(0f, halfW * 0.94f - pr) * cfg.range / 100f
        val my = max(0f, halfH * 0.94f - pr) * cfg.range / 100f
        val bw = cur[5]
        val ex = gx * (1f - bw) + cur[3] * bw
        val ey = gy * (1f - bw) + cur[4] * bw
        c.drawCircle(cx + ex * mx, cy + ey * my, pr, pupilPaint)

        // mí (vẽ đen đè lên, vô hình trên nền viên thuốc đen)
        val up = cur[0] + (0.92f - cur[0]) * blink
        val low = cur[2]
        if (up > 0.003f || low > 0.003f) {
            c.save()
            c.translate(cx, cy)
            c.scale(halfW, halfH)
            if (up > 0.003f) {
                val y0 = -1f + 2f * up
                val sl = cur[1] * sign
                lid.reset()
                lid.moveTo(-1.2f, -1.2f)
                lid.lineTo(1.2f, -1.2f)
                lid.lineTo(1.2f, y0 + 1.2f * sl)
                lid.lineTo(-1.2f, y0 - 1.2f * sl)
                lid.close()
                c.drawPath(lid, lidPaint)
            }
            if (low > 0.003f) {
                val yE = 1f - 2f * low
                val rise = 0.9f * low
                lid.reset()
                lid.moveTo(-1.2f, 1.2f)
                lid.lineTo(-1.2f, yE + 0.1f)
                lid.quadTo(0f, yE - 2f * rise, 1.2f, yE + 0.1f)
                lid.lineTo(1.2f, 1.2f)
                lid.close()
                c.drawPath(lid, lidPaint)
            }
            c.restore()
        }
    }
}
