package com.byhim.app

import android.content.res.Resources
import android.graphics.*
import kotlin.math.*

private const val S = 64
private const val N = 32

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
    private var lookUntil = 0L; private var side = 1; private var jumpAt = -10000L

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

    fun draw(canvas: Canvas, n: Int, color: Int, time: Long, step: Float, cx: Float, cy: Float, width: Float, height: Float,
             since: Float, shown: Float, finger: PointF?) {
        if (shown <= 0f) return
        val moving = android.animation.ValueAnimator.areAnimatorsEnabled()
        if (born == 0L) born = time
        if (n != page) {
            if (page >= 0) { keep(); changed = time }
            page = n
        }
        val r = boundsOf(n)
        cell = min(width / r.width(), height / (r.height() + 5))
        left = cx - cell * r.exactCenterX()
        top = cy - cell * (r.exactCenterY() - 2.5f)
        if (finger != null) {
            lookUntil = time + 1200; side = if (finger.x < cx) 1 else 2
        }
        val frame = if (moving) (progress(since) * (N - 1)).roundToInt() else N - 1
        val row = if (time < lookUntil) side else 0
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
            paint.color = c; paint.alpha = (shown * 255).toInt()
            canvas.drawRect(rx, ry, rx + size, ry + size, paint)
        }
    }
}

/** خلفية ليل بيكسل بدرجات لون الصفحة: سما متدرجة على شرايط، قمر، نجوم، وجبال. */
object PixelBack {
    fun make(w: Float, h: Float, color: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); val p = Paint()
        val hsv = FloatArray(3).also { Color.colorToHSV(color, it) }
        fun tone(s: Float, v: Float, turn: Float = 0f) = Color.HSVToColor(floatArrayOf((hsv[0] + turn + 360) % 360, s, v))
        val u = max(3, (w / 96).toInt())
        fun cell(x: Int, y: Int, color: Int, wide: Int = 1, tall: Int = 1) {
            p.color = color
            c.drawRect((x * u).toFloat(), (y * u).toFloat(), ((x + wide) * u).toFloat(), ((y + tall) * u).toFloat(), p)
        }
        val cols = w.toInt() / u + 1; val rows = h.toInt() / u + 1
        val ground = (rows * .6f).toInt()
        val sky = intArrayOf(tone(.75f, .13f, 25f), tone(.75f, .18f, 18f), tone(.72f, .24f, 10f), tone(.68f, .31f), tone(.62f, .39f, -8f))
        c.drawColor(Color.BLACK)
        for (y in 0 until ground) {
            val f = y / ground.toFloat() * (sky.size - 1)
            val k = f.toInt()
            for (x in 0 until cols) {
                // تنقيط بين كل شريط والتاني
                val next = f - k > .66f && (x + y) % 2 == 0
                cell(x, y, sky[min(sky.size - 1, if (next) k + 1 else k)])
            }
        }
        val r = java.util.Random(7)
        repeat(70) { cell(r.nextInt(cols), r.nextInt(ground * 2 / 3), tone(.15f, if (it % 3 == 0) 1f else .6f)) }
        val mx = cols - 17; val my = rows / 9
        for (y in -7..7) for (x in -7..7) if (x * x + y * y <= 46 && (x + 4) * (x + 4) + (y + 2) * (y + 2) > 30) cell(mx + x, my + y, tone(.12f, 1f))
        fun hills(base: Int, amp: Int, color: Int, seed: Float) {
            for (x in 0 until cols) {
                val t = base - (amp * abs(sin(x * .07f + seed)) + 3 * abs(sin(x * .23f + seed * 2))).toInt()
                cell(x, t, color, 1, rows - t)
            }
        }
        hills(ground - 6, 14, tone(.7f, .22f), 1f)
        hills(ground + 2, 9, tone(.75f, .14f), 4f)
        hills(ground + 8, 4, tone(.8f, .07f), 2f)
        p.shader = LinearGradient(0f, h * .6f, 0f, h * .72f, 0, Color.BLACK, Shader.TileMode.CLAMP)
        c.drawRect(0f, h * .6f, w, h, p)
        return bmp
    }
}
