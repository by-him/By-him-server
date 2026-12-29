package com.byhim.app

import android.graphics.*
import kotlin.math.*

/** بيرسم مشاهد [IntroArt] بنقط دايرية: بتتنافر من اللمس، ومع تغيير الصفحة بتسافر للرسمة الجديدة. */
class IntroDots {
    private class Frame(val cells: IntArray, val colors: IntArray)
    private val art = IntroArt()
    private val scenes = HashMap<Int, Array<Frame?>>()
    private val sheet = Bitmap.createBitmap(SIZE, ROWS, Bitmap.Config.ARGB_8888)
    private val pen = Canvas(sheet).apply { scale(SIZE / 100f, SIZE / 100f) }
    private val pixels = IntArray(SIZE * ROWS)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val px = FloatArray(SIZE * ROWS); private val py = FloatArray(SIZE * ROWS)
    private val fromX = FloatArray(SIZE * ROWS); private val fromY = FloatArray(SIZE * ROWS)
    private var shownCount = 0; private var fromCount = 0; private var lastScene = -1
    private var shake = 0f

    fun scatter(force: Float) { shake = force / 12f }

    /** كل لقطة بتترسم مرة واحدة وتتحفظ. */
    private fun frame(n: Int, color: Int, f: Int) = scenes.getOrPut(n) { arrayOfNulls(FRAMES) }.let { all ->
        all[f] ?: run {
            sheet.eraseColor(0)
            art.draw(pen, n, color, f * IntroArt.LOOP / FRAMES)
            sheet.getPixels(pixels, 0, SIZE, 0, 0, SIZE, ROWS)
            // الظلال والشفاف الخفيف مبيتحولوش لنقط
            val cells = pixels.indices.filter { pixels[it] ushr 24 > 110 }.toIntArray()
            Frame(cells, IntArray(cells.size) { pixels[cells[it]] }).also { all[f] = it }
        }
    }

    fun draw(canvas: Canvas, n: Int, color: Int, time: Long, step: Float, cx: Float, cy: Float, width: Float, height: Float,
             since: Float, shown: Float, finger: PointF?) {
        if (shown <= 0f) return
        if (n != lastScene) { fromCount = shownCount; px.copyInto(fromX); py.copyInto(fromY); lastScene = n }
        val moving = android.animation.ValueAnimator.areAnimatorsEnabled()
        // اللفة بتبدأ من أولها مع كل صفحة، فالمحادثة تتشاف من السؤال
        val at = if (moving) ((since.coerceAtLeast(0f) * 1000 / FRAME_MS).toLong() % FRAMES).toInt() else FRAMES * 3 / 4
        val now = frame(n, color, at)
        val wide = width / SIZE; val tall = height / ROWS
        val size = min(wide, tall)
        val clock = (time % 100_000) / 400f
        shake *= .9f.pow(step)
        for (i in now.cells.indices) {
            val cell = now.cells[i]
            var x = cx + (cell % SIZE - SIZE / 2 + .5f) * wide
            var y = cy + (cell / SIZE - ROWS / 2 + .5f) * tall
            val t = ((since - (i % 17) * .018f) / .7f).coerceIn(0f, 1f)
            if (t < 1f) {
                val e = 1 - (1 - t).pow(3)
                val sx = if (fromCount > 0) fromX[i % fromCount] else cx + sin(i * 12.9f) * width / 2
                val sy = if (fromCount > 0) fromY[i % fromCount] else cy + cos(i * 7.3f) * height / 2
                x = sx + (x - sx) * e; y = sy + (y - sy) * e
            }
            if (shake > .02f) { x += sin(i * 3.7f) * shake * width / 30; y += cos(i * 5.1f) * shake * width / 30 }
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

    private companion object {
        const val SIZE = 70
        const val ROWS = 84 // نفس نسبة 100×120
        const val FRAMES = 80
        const val FRAME_MS = 75 // 80 × 75 = لفة 6 ثواني
    }
}
