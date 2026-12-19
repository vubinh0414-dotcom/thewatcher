package com.vubinh.thewatcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.View
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Viên thuốc đen + 2 con mắt vẽ tay, con ngươi đảo ngẫu nhiên và thỉnh thoảng nheo. */
class EyesView(ctx: Context) : View(ctx) {

    var cfg: EyeConfig = Prefs.load(ctx)
        set(value) {
            field = value
            invalidate()
        }

    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }

    private val blobL = makeBlob(11)
    private val blobR = makeBlob(27)
    private val tmp = Path()
    private val m = Matrix()
    private val rnd = Random()

    // --- trạng thái animation ---
    private var gx = 0f
    private var gy = 0f
    private var fromX = 0f
    private var fromY = 0f
    private var toX = 0f
    private var toY = 0f
    private var moveStart = 0L
    private var moveDur = 1L
    private var nextMove = 0L

    private var sqStart = -1L
    private var sqUp = 150L
    private var sqHold = 500L
    private var sqDown = 220L
    private var sqNext = 0L
    private var inited = false

    private fun smooth(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    private fun rr(a: Float, b: Float): Float = a + rnd.nextFloat() * (b - a)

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

    private fun pickTarget(now: Long) {
        val sp = max(0.2f, cfg.speed / 100f)
        fromX = gx
        fromY = gy
        if (rnd.nextFloat() < 0.3f) {
            // trôi nhẹ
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
        val f = cfg.squintFreq / 100f
        if (f <= 0.001f || cfg.squint <= 0.5f) {
            sqNext = Long.MAX_VALUE
            return
        }
        val sp = max(0.2f, cfg.speed / 100f)
        val avg = (12000f - 9500f * f) / sp
        sqNext = now + (avg * rr(0.6f, 1.4f)).toLong()
    }

    /** Trả về true nếu đang có chuyển động cần vẽ liên tục. */
    private fun update(now: Long): Boolean {
        if (!inited) {
            inited = true
            nextMove = now + 600
            moveStart = now
            moveDur = 1
            scheduleSquint(now)
        }
        if (now >= nextMove) pickTarget(now)
        val p = ((now - moveStart).toFloat() / moveDur.toFloat()).coerceIn(0f, 1f)
        val e = smooth(p)
        gx = fromX + (toX - fromX) * e
        gy = fromY + (toY - fromY) * e

        if (sqStart < 0 && now >= sqNext) {
            val sp = max(0.2f, cfg.speed / 100f)
            sqStart = now
            sqUp = (rr(120f, 180f) / sp).toLong().coerceAtLeast(40L)
            sqHold = (rr(350f, 900f) / sp).toLong()
            sqDown = (rr(180f, 280f) / sp).toLong().coerceAtLeast(40L)
        }
        return p < 1f || sqStart >= 0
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
    private var sqCur = 0f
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
        val sqv = sqCur

        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val d = resources.displayMetrics.density

        c.drawRoundRect(0f, 0f, w, h, h / 2f, h / 2f, pillPaint)

        val margin = cfg.margin * d
        var eh = h * cfg.eyeScale / 100f
        var ew = eh * cfg.eyeAspect / 100f
        val maxW = (w - 2f * margin) / 2f - 1f
        if (maxW > 0f && ew > maxW) {
            val k = maxW / ew
            ew *= k
            eh *= k
        }
        val cy = h / 2f
        val sq = 1f - cfg.squint / 100f * sqv

        drawEye(c, blobL, margin + ew / 2f, cy, ew, eh, sq)
        drawEye(c, blobR, w - margin - ew / 2f, cy, ew, eh, sq)

    }

    private fun drawEye(
        c: Canvas, blob: Path,
        cx: Float, cy: Float, ew: Float, eh: Float, sq: Float
    ) {
        val halfW = ew / 2f
        val halfH = eh / 2f * sq
        m.reset()
        m.setScale(halfW, halfH)
        m.postTranslate(cx, cy)
        blob.transform(m, tmp)
        c.drawPath(tmp, whitePaint)

        val pr = eh * cfg.pupil / 200f
        val mx = max(0f, halfW * 0.94f - pr) * cfg.range / 100f
        val my = max(0f, halfH * 0.94f - pr) * cfg.range / 100f
        c.drawCircle(cx + gx * mx, cy + gy * my, pr, pupilPaint)
    }
}
