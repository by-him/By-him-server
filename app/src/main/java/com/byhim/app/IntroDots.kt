package com.byhim.app

import android.graphics.*
import kotlin.math.*

/** نقط كبيرة بترسم أشكال [IntroArt]: بتتحوّل بين الصفحات، وبتتنافر من الصباع وترجع بسوستة. */
class IntroDots {
    private val art = IntroArt()
    private val shapes = HashMap<Int, FloatArray>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ox = FloatArray(MAX); private val oy = FloatArray(MAX)
    private val vx = FloatArray(MAX); private val vy = FloatArray(MAX)
    private val lastX = FloatArray(MAX); private val lastY = FloatArray(MAX)
    private val fromX = FloatArray(MAX); private val fromY = FloatArray(MAX)
    private var count = 0; private var fromCount = 0; private var lastScene = -1
    private var oldFinger: PointF? = null
    private var shake = 0f
    private val at = FloatArray(2)
    // مجموعة لكل (مقاس × لمعان) علشان آلاف الذرّات تترسم بسرعة
    private val groups = Array(9) { FloatArray(MAX * 2) }
    private val used = IntArray(9)

    fun scatter(force: Float) { shake = force / 12f }

    fun draw(canvas: Canvas, n: Int, color: Int, time: Long, step: Float, cx: Float, cy: Float, width: Float, height: Float,
             since: Float, shown: Float, finger: PointF?) {
        if (shown <= 0f) return
        if (n != lastScene) { fromCount = count; lastX.copyInto(fromX); lastY.copyInto(fromY); lastScene = n }
        val pts = shapes.getOrPut(n) { art.points(n) }
        count = min(pts.size / 3, MAX)
        val moving = android.animation.ValueAnimator.areAnimatorsEnabled()
        val unit = min(width, height) / 108f
        val clock = if (moving) (time % 600_000) / 1000f else 0f
        val dt = step.coerceAtMost(2f)
        // سرعة الصباع بتزق النقط في اتجاه حركته
        val last = oldFinger
        val mx = if (finger != null && last != null) finger.x - last.x else 0f
        val my = if (finger != null && last != null) finger.y - last.y else 0f
        oldFinger = finger?.let { PointF(it.x, it.y) }
        shake *= .9f.pow(step)
        val tint = Color.rgb((Color.red(color) + 255 * 3) / 4, (Color.green(color) + 255 * 3) / 4, (Color.blue(color) + 255 * 3) / 4)
        used.fill(0)
        val p = if (moving) art.progress(since - .9f) else 1f
        for (i in 0 until count) {
            val seed = (i * 73 % 101) / 101f
            val seen = art.move(n, pts[i * 3 + 2].toInt(), p, seed, pts[i * 3] + 50, pts[i * 3 + 1] + 50, clock, at)
            val lx = at[0] - 50; val ly = at[1] - 50
            var x = cx + lx * unit + sin(clock * 1.7f + i) * unit * .35f
            var y = cy + ly * unit + cos(clock * 1.4f + i * 2) * unit * .35f
            val t = if (moving) ((since - seed * .2f) / 1.1f).coerceIn(0f, 1f) else 1f
            if (t < 1f) {
                val j = if (fromCount > 0) i * 131 % fromCount else 0
                val sx = if (fromCount > 0) fromX[j] else cx + cos(i * 2.4f) * width * (.5f + seed * .5f)
                val sy = if (fromCount > 0) fromY[j] else cy + sin(i * 2.4f) * height * (.5f + seed * .5f)
                val radius = unit * 30 * sqrt((i * 37 % 997) / 997f)
                val angle = i * 2.399f + t * 4f
                val bx = cx + cos(angle) * radius; val by = cy + sin(angle) * radius
                if (t < .5f) { val e = smooth(t * 2); x = sx + (bx - sx) * e; y = sy + (by - sy) * e }
                else { val e = smooth(t * 2 - 1); x = bx + (x - bx) * e; y = by + (y - by) * e }
            }
            finger?.let {
                val dx = x + ox[i] - it.x; val dy = y + oy[i] - it.y
                val d = max(sqrt(dx * dx + dy * dy), 1f)
                val reach = unit * 22
                if (d < reach) {
                    val push = (reach - d + seed * unit * 2) * .16f * dt
                    vx[i] += dx / d * push + mx * .08f
                    vy[i] += dy / d * push + my * .08f
                }
            }
            // سوستة ناعمة، وكل نقطة ليها وزن شوية مختلف
            val spring = (.03f + seed * .025f) * dt
            val drag = .78f.pow(dt)
            vx[i] = (vx[i] - ox[i] * spring) * drag; vy[i] = (vy[i] - oy[i] * spring) * drag
            ox[i] += vx[i] * dt; oy[i] += vy[i] * dt
            lastX[i] = x + ox[i]; lastY[i] = y + oy[i]
            val jitter = if (shake > .02f) sin(i * 3.7f + time * .05f) * shake * unit else 0f
            if (!seen) continue
            val glow = ((sin(clock * 2.4f + i * .9f) + 1) * 1.49f).toInt().coerceIn(0, 2)
            val g = (i % 3) * 3 + glow
            groups[g][used[g]++] = lastX[i] + jitter; groups[g][used[g]++] = lastY[i] - jitter
        }
        paint.strokeCap = Paint.Cap.ROUND
        for (g in 0 until 9) {
            paint.color = if (g / 3 == 0) tint else Color.WHITE
            paint.alpha = (shown * ALPHAS[g % 3]).toInt()
            paint.strokeWidth = unit * SIZES[g / 3]
            canvas.drawPoints(groups[g], 0, used[g], paint)
        }
    }

    private fun smooth(t: Float) = t * t * (3 - 2 * t)

    private companion object {
        const val MAX = IntroArt.COUNT
        val SIZES = floatArrayOf(.65f, .95f, 1.45f)
        val ALPHAS = intArrayOf(120, 200, 255)
    }
}
