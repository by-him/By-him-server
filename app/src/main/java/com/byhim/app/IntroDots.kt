package com.byhim.app

import android.graphics.*
import kotlin.math.*

/** بيرسم مشاهد IntroScenes بنقط دايرية، ومع تغيير الصفحة النقط بتسافر للرسمة الجديدة. */
class IntroDots(@Suppress("UNUSED_PARAMETER") face: Typeface) {
    private class Frame(val cells: IntArray, val colors: IntArray)
    private val scenes = HashMap<Int, Array<Frame?>>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val max = Grid.SIZE * Grid.SIZE
    private val px = FloatArray(max); private val py = FloatArray(max)
    private val fromX = FloatArray(max); private val fromY = FloatArray(max)
    private var shownCount = 0; private var fromCount = 0; private var lastScene = -1
    private var shake = 0f

    fun scatter(force: Float) { shake = force / 12f }

    private val centers = HashMap<Int, PointF>()
    /** إزاحة بالخلايا تخلي كل رسمة في النص، وثابتة طول الحركة علشان متتهزش. */
    private fun center(n: Int) = centers.getOrPut(n) {
        val cells = (0 until FRAMES step 8).flatMap { frame(n, it).cells.asList() }
        val xs = cells.map { it % Grid.SIZE }; val ys = cells.map { it / Grid.SIZE }
        PointF((Grid.SIZE - 1 - (xs.minOrNull()!! + xs.maxOrNull()!!)) / 2f, (Grid.SIZE - 1 - (ys.minOrNull()!! + ys.maxOrNull()!!)) / 2f)
    }

    private fun frame(n: Int, f: Int) = scenes.getOrPut(n) { arrayOfNulls(FRAMES) }.let { all ->
        all[f] ?: Grid.frame(n, f / FRAMES.toFloat()).let { px ->
            val cells = px.indices.filter { px[it] != 0 }.toIntArray()
            Frame(cells, IntArray(cells.size) { px[cells[it]] }).also { all[f] = it }
        }
    }

    fun draw(canvas: Canvas, n: Int, time: Long, step: Float, cx: Float, cy: Float, k: Float, since: Float, shown: Float, finger: PointF?) {
        if (shown <= 0f) return
        if (n != lastScene) { fromCount = shownCount; px.copyInto(fromX); py.copyInto(fromY); lastScene = n }
        val moving = android.animation.ValueAnimator.areAnimatorsEnabled()
        val now = frame(n, if (moving) ((time / 75) % FRAMES).toInt() else FRAMES * 9 / 10)
        val size = k * 100 / Grid.SIZE
        val clock = (time % 100_000) / 400f
        shake *= .9f.pow(step)
        val off = center(n)
        for (i in now.cells.indices) {
            val cell = now.cells[i]
            var x = cx + (cell % Grid.SIZE - Grid.SIZE / 2 + .5f + off.x) * size
            var y = cy + (cell / Grid.SIZE - Grid.SIZE / 2 + .5f + off.y) * size
            val t = ((since - (i % 17) * .018f) / .7f).coerceIn(0f, 1f)
            if (t < 1f) {
                val e = 1 - (1 - t).pow(3)
                val sx = if (fromCount > 0) fromX[i % fromCount] else cx + sin(i * 12.9f) * 30 * size
                val sy = if (fromCount > 0) fromY[i % fromCount] else cy + cos(i * 7.3f) * 30 * size
                x = sx + (x - sx) * e; y = sy + (y - sy) * e
            }
            if (shake > .02f) { x += sin(i * 3.7f) * shake * size * 2; y += cos(i * 5.1f) * shake * size * 2 }
            finger?.let {
                val dx = x - it.x; val dy = y - it.y; val d = max(sqrt(dx * dx + dy * dy), 1f)
                if (d < 60) { x += dx / d * (60 - d) * .4f; y += dy / d * (60 - d) * .4f }
            }
            px[i] = x; py[i] = y
            paint.color = (now.colors[i] and 0xFFFFFF) or ((shown * 255).toInt() shl 24)
            canvas.drawCircle(x, y, size * (.43f + .05f * sin(clock + (cell % 7))), paint)
        }
        shownCount = now.cells.size
    }

    private companion object { const val FRAMES = 64 }
}
