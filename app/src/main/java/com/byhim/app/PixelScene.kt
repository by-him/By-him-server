package com.byhim.app

import android.content.res.Resources
import android.graphics.*
import kotlin.math.*

private const val S = 64
private const val N = 48

/** مشاهد المقدمة: فريمات بيكسل جاهزة بتتقدّم لوحدها، وبتتفك وتتجمع بين الصفحات. */
class PixelScene(private val res: Resources) {
    private val sheets = HashMap<Int, Bitmap>()
    private val bounds = HashMap<Int, Rect>()
    private val grid = IntArray(S * S); private val old = IntArray(S * S)
    private val oldX = FloatArray(S * S); private val oldY = FloatArray(S * S)
    private val ox = FloatArray(S * S); private val oy = FloatArray(S * S)
    private val vx = FloatArray(S * S); private val vy = FloatArray(S * S)
    private val paint = Paint()
    private var page = -1; private var oldCount = 0; private var oldCell = 0f
    private var left = 0f; private var top = 0f; private var cell = 0f
    private var born = 0L; private var changed = -10000L
    private var lookUntil = 0L; private var side = 1; private var wind = 0f; private var waveUntil = 0L; private var touching = false
    private var oldPage = -1
    private val backs = HashMap<Int, Bitmap>(); private val dst = RectF(); private val bgPaint = Paint() private var jumpAt = -10000L

    fun scatter(force: Float) { jumpAt = android.os.SystemClock.uptimeMillis() }

    private fun sheet(n: Int) = sheets.getOrPut(n) {
        val id = intArrayOf(R.drawable.intro_0, R.drawable.intro_1, R.drawable.intro_2,
            R.drawable.intro_3, R.drawable.intro_4, R.drawable.intro_5)[n.coerceIn(0, 5)]
        BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false })
    }

    private fun boundsOf(n: Int) = bounds.getOrPut(n) {
        val r = Rect()
        for (f in 0 until N) {
            sheet(n).getPixels(grid, 0, S, f * S, 0, S, S)
            for (i in grid.indices) if (grid[i] ushr 24 != 0) r.union(i % S, i / S, i % S + 1, i / S + 1)
        }
        r
    }

    /** يتقدّم ٥ ثواني، يقف ٣، ويرجع بالعكس. */
    private fun progress(seconds: Float): Float {
        val s = max(0f, seconds) % 11f
        return when { s < 6.4f -> s / 6.4f; s < 8.5f -> 1f; else -> (11f - s) / 2.5f }
    }

    private fun ease(v: Float) = v.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    private fun keep() {
        oldCount = 0
        for (i in grid.indices) if (grid[i] ushr 24 != 0) {
            old[oldCount] = grid[i]
            oldX[oldCount] = left + (i % S) * cell + ox[i]; oldY[oldCount] = top + (i / S) * cell + oy[i]
            oldCount++
        }
        oldCell = cell
    }

    private val airX = FloatArray(40); private val airY = FloatArray(40)
    private val airVX = FloatArray(40); private val airVY = FloatArray(40)

    /** تلج، ورق ورد، سحاب، فراشات ليل، وورق شجر: بتتحرك مع اتجاه الصباع وتهرب منه. */
    private fun weather(canvas: Canvas, n: Int, time: Long, step: Float, w: Float, h: Float, shown: Float,
                        finger: PointF?, moving: Boolean) {
        val clock = if (moving) (time % 600_000) / 1000f else 0f
        val dt = step.coerceAtMost(2f)
        val count = if (n == 2) 6 else 34
        for (k in 0 until count) {
            val seed = k * .61803f % 1f
            val fall = when (n) { 0 -> 22f + seed * 26; 1 -> 18f + seed * 20; 4 -> 26f + seed * 22; 3 -> 0f; else -> 0f }
            val drift = when (n) { 2 -> 7f + seed * 6; 1 -> 12f; else -> 0f }
            var x = (seed * 7.31f * w + clock * drift + sin(clock + k) * 9) % w
            var y = (k * 53f % h + clock * fall) % h
            if (n == 2) y = 60f + k * h * .09f
            if (n == 3) y = h * .15f + k * 37f % (h * .75f) + sin(clock * 1.3f + k) * 12
            x += airX[k]; y += airY[k]
            if (finger != null) {
                val dx = x - finger.x; val dy = y - finger.y
                val d = hypot(dx, dy)
                if (d < 80f && d > .1f) { val f = (1 - d / 80f) * 1.8f * dt; airVX[k] += dx / d * f; airVY[k] += dy / d * f }
            }
            airVX[k] = (airVX[k] + wind * .35f * dt - airX[k] * .012f * dt) * .9f
            airVY[k] = (airVY[k] - airY[k] * .012f * dt) * .9f
            airX[k] += airVX[k] * dt; airY[k] += airVY[k] * dt
            paint.color = when (n) {
                0 -> Color.WHITE
                1 -> if (k % 2 == 0) 0xFFFFB7CE.toInt() else 0xFFFF8FB3.toInt()
                2 -> 0xFFFFF6E8.toInt()
                3 -> 0xFFFFE27A.toInt()
                else -> if (k % 2 == 0) 0xFF8FD97C.toInt() else 0xFF2E8B57.toInt()
            }
            val glow = if (n == 3) .35f + .65f * abs(sin(clock * 2 + k)) else .9f
            paint.alpha = (shown * glow * 255).toInt()
            when (n) {
                2 -> { canvas.drawRect(x, y + 6, x + 40, y + 14, paint); canvas.drawRect(x + 8, y, x + 28, y + 6, paint) }
                0, 3 -> canvas.drawRect(x, y, x + 3 + k % 2, y + 3 + k % 2, paint)
                else -> {
                    val flip = if (sin(clock * 4 + k) > 0) 6f else 0f
                    canvas.drawRect(x, y, x + 6, y + 4, paint)
                    canvas.drawRect(x + flip - 2, y + 4, x + flip + 3, y + 7, paint)
                }
            }
        }
    }

    /** الأرض والمنظر بنفس حجم بيكسل الشخصية، علشان يبقوا مشهد واحد. */
    private fun scenery(canvas: Canvas, n: Int, time: Long, cx: Float, shown: Float) {
        val ids = intArrayOf(R.drawable.bg_0, R.drawable.bg_1, R.drawable.bg_2, R.drawable.bg_3, R.drawable.bg_4)
        fun put(k: Int, a: Float) {
            val bmp = backs.getOrPut(k) { BitmapFactory.decodeResource(res, ids[k], BitmapFactory.Options().apply { inScaled = false }) }
            val y = top + 63 * cell - 150 * cell
            dst.set(cx - 36 * cell, y, cx + 36 * cell, y + 200 * cell)
            bgPaint.alpha = (a * 255).toInt()
            canvas.drawBitmap(bmp, null, dst, bgPaint)
        }
        val t = ((time - changed) / 700f).coerceIn(0f, 1f)
        if (t < 1f && oldPage >= 0) put(oldPage.coerceAtMost(4), shown)
        put(n, shown * t)
    }

    fun draw(canvas: Canvas, n: Int, color: Int, time: Long, step: Float, cx: Float, cy: Float, width: Float, height: Float,
             since: Float, shown: Float, finger: PointF?) {
        if (shown <= 0f) return
        val moving = android.animation.ValueAnimator.areAnimatorsEnabled()
        if (born == 0L) born = time
        if (n != page) {
            if (page >= 0) { keep(); changed = time; oldPage = page }
            page = n
        }
        wind += ((if (finger != null) (finger.x - cx) / width * 2f else 0f) - wind) * .08f
        val r = boundsOf(n)
        // أكبر مقاس، والأرض ثابتة فوق النصوص بمسافة
        cell = min((width + 16) / r.width(), height / (S - r.top + 2))
        left = cx - cell * r.exactCenterX()
        top = cy + height / 2 - S * cell
        scenery(canvas, n.coerceAtMost(4), time, cx, shown)
        if (touching && finger == null) waveUntil = time + 1400
        touching = finger != null
        if (finger != null) {
            lookUntil = time + 100
            // يبص على اتجاه الصباع: شمال، يمين، فوق، تحت
            val dx = finger.x - cx; val dy = finger.y - cy
            side = if (abs(dx) > abs(dy)) (if (dx < 0) 1 else 2) else (if (dy < 0) 3 else 4)
        }
        val frame = if (moving) (progress(since) * (N - 1)).roundToInt() else N - 1
        val row = when {
            time < lookUntil -> side
            time < waveUntil -> 5 + (time / 180 % 2).toInt()
            else -> 0
        }
        weather(canvas, n.coerceAtMost(4), time, step, cx * 2, cy + height / 2, shown, finger, moving)
        sheet(n).getPixels(grid, 0, S, frame * S, row * S, S, S)

        val enter = if (moving) ease((time - born) / 900f) else 1f
        val hop = (time - jumpAt) / 500f
        val float = if (!moving) 0f else sin(time % 100_000 / 500f) * cell * .7f -
            (if (hop in 0f..1f) sin(hop * PI.toFloat()) * cell * 3 else 0f) - (1 - enter) * cell * 26
        val t = if (moving) (time - changed) / 950f else 1f
        val morph = t < 1f && oldCount > 0
        val total = if (morph) grid.count { it ushr 24 != 0 } else 0
        var k = 0
        val dt = step.coerceAtMost(2f)
        val radius = cell * 7
        for (i in grid.indices) {
            var rx = left + (i % S) * cell; var ry = top + (i / S) * cell + float
            if (finger != null) {
                val dx = rx + ox[i] - finger.x; val dy = ry + oy[i] - finger.y
                val d = hypot(dx, dy)
                if (d < radius && d > .1f) { val f = (1 - d / radius) * 2f * dt; vx[i] += dx / d * f; vy[i] += dy / d * f }
            }
            vx[i] = (vx[i] - ox[i] * .14f * dt) * .76f; vy[i] = (vy[i] - oy[i] * .14f * dt) * .76f
            ox[i] += vx[i] * dt; oy[i] += vy[i] * dt
            var c = grid[i]
            if (c ushr 24 == 0) continue
            rx += ox[i]; ry += oy[i]
            var size = cell
            if (morph) {
                val from = (k.toLong() * oldCount / total).toInt()
                val h1 = (k * 37 % 101) / 101f; val h2 = (k * 53 % 97) / 97f
                val e = ease((t - h1 * .3f) / .7f)
                val burst = sin(e * PI.toFloat()) * cell * 8
                rx = oldX[from] + (rx - oldX[from]) * e + cos(h2 * 6.28f) * burst
                ry = oldY[from] + (ry - oldY[from]) * e + sin(h2 * 6.28f) * burst
                size = (oldCell + (cell - oldCell) * e) * (1 - .3f * sin(e * PI.toFloat()))
                if (e < .5f) c = old[from]
                k++
            }
            paint.color = c; paint.alpha = (shown * (c ushr 24)).toInt()
            canvas.drawRect(rx, ry, rx + size, ry + size, paint)
        }
    }
}

/** خلفية كل صفحة حسب لونها: تلج، ورد وقت الغروب، صبح، ليل، ورق أخضر. */
object PixelBack {
    fun make(res: Resources, w: Float, h: Float, color: Int): Bitmap {
        val hue = FloatArray(3).also { Color.colorToHSV(color, it) }[0]
        val id = when {
            hue < 20f || hue > 290f -> R.drawable.bg_1
            hue < 70f -> R.drawable.bg_2
            hue < 175f -> R.drawable.bg_4
            hue < 215f -> R.drawable.bg_0
            else -> R.drawable.bg_3
        }
        return BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false })
    }
}
