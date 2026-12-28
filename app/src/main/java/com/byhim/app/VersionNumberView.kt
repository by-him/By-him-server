package com.byhim.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import kotlin.math.*

private const val N = 120

/** Native port of the version number in update.html: same outlines, same timing. */
class VersionNumberView(context: Context) : View(context) {
    private class Glyph(val contours: List<FloatArray>)

    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL_AND_STROKE
        strokeWidth = 2f
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path().apply { fillType = Path.FillType.EVEN_ODD }
    private val box = RectF()
    private var from = ""
    private var to = ""
    private var a = listOf<Glyph>()
    private var b = listOf<Glyph>()
    private var start = 0L
    private var done: (() -> Unit)? = null

    fun show(version: String) {
        done = null
        from = version; to = version
        a = glyphs(version); b = a
        fit(); build(4001f); invalidate()
    }

    fun melt(old: String, new: String, onDone: () -> Unit) {
        from = old; to = new
        a = glyphs(old); b = glyphs(new)
        done = onDone
        start = SystemClock.uptimeMillis()
        fit(); build(0f); invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (box.isEmpty) return
        done?.let {
            val ms = (SystemClock.uptimeMillis() - start).toFloat()
            build(ms)
            if (ms > 4000f) { done = null; post(it) } else postInvalidateOnAnimation()
        }
        val s = min(width / box.width(), height / box.height())
        canvas.translate((width - box.width() * s) / 2, (height - box.height() * s) / 2)
        canvas.scale(s, s)
        canvas.translate(-box.left, -box.top)
        canvas.drawPath(path, ink)
    }

    private fun glyphs(text: String): List<Glyph> {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.typeface = resources.getFont(R.font.anton)
        paint.textSize = 240f
        var x = 0f
        return text.take(8).map { ch ->
            val p = Path()
            paint.getTextPath(ch.toString(), 0, 1, x, 0f, p)
            p.op(Path(), Path.Op.UNION)
            x += paint.measureText(ch.toString())
            val m = PathMeasure(p, true)
            val found = ArrayList<Pair<Float, FloatArray>>()
            val at = FloatArray(2)
            do {
                val len = m.length
                if (len <= 0f) continue
                val pts = FloatArray(N * 2)
                for (k in 0 until N) {
                    m.getPosTan(len * k / N, at, null)
                    pts[k * 2] = at[0]; pts[k * 2 + 1] = at[1]
                }
                found.add(len to pts)
            } while (m.nextContour())
            Glyph(found.sortedByDescending { it.first }.map { it.second })
        }
    }

    private fun fit() {
        val all = b.flatMap { it.contours }
        if (all.isEmpty()) return
        box.set(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        for (c in all) for (i in 0 until N) {
            box.left = min(box.left, c[i * 2]); box.right = max(box.right, c[i * 2])
            box.top = min(box.top, c[i * 2 + 1]); box.bottom = max(box.bottom, c[i * 2 + 1])
        }
        box.inset(-8f, -8f)
    }

    private fun ease(value: Float): Float {
        val v = value.coerceIn(0f, 1f)
        return v * v * v * (v * (v * 6 - 15) + 10)
    }

    private fun mix(p: Float, q: Float, t: Float) = p + (q - p) * t

    private fun add(c: FloatArray) {
        path.moveTo(c[0], c[1])
        for (i in 1 until N) path.lineTo(c[i * 2], c[i * 2 + 1])
        path.close()
    }

    private fun mid(c: FloatArray): Pair<Float, Float> {
        var x = 0f; var y = 0f
        for (i in 0 until N) { x += c[i * 2] / N; y += c[i * 2 + 1] / N }
        return x to y
    }

    /** Same winding, starting at the point nearest the top. */
    private fun turn(src: FloatArray): FloatArray {
        val (cx, cy) = mid(src)
        var area = 0f
        for (i in 0 until N) {
            val n = (i + 1) % N
            area += src[i * 2] * src[n * 2 + 1] - src[n * 2] * src[i * 2 + 1]
        }
        val c = if (area >= 0) src else FloatArray(N * 2) { src[(N - 1 - it / 2) * 2 + it % 2] }
        fun far(i: Int) = abs(atan2(c[i * 2 + 1] - cy, c[i * 2] - cx) + PI.toFloat() / 2)
        var k = 0
        for (i in 1 until N) if (far(i) < far(k)) k = i
        return FloatArray(N * 2) { c[(it + k * 2) % (N * 2)] }
    }

    private fun shrink(h: FloatArray, s: Float) {
        if (s <= 0f) return
        val (x, y) = mid(h)
        add(FloatArray(N * 2) { mix(if (it % 2 == 0) x else y, h[it], s) })
    }

    private fun build(ms: Float) {
        path.rewind()
        val u = ease((ms - 900) / 1200)
        val v = ease((ms - 2800) / 1200)
        b.forEachIndexed { i, to0 ->
            val old = a.getOrNull(i) ?: to0
            if (ms > 4000f || from.getOrNull(i) == to[i] || old.contours.isEmpty() || to0.contours.isEmpty()) {
                to0.contours.forEach(::add)
                return@forEachIndexed
            }
            val first = turn(old.contours[0])
            val last = turn(to0.contours[0])
            val (cx, cy) = mid(to0.contours[0])
            val liquid = u * (1 - v)
            val ys = (0 until N).map { to0.contours[0][it * 2 + 1] }
            val radius = (ys.maxOf { it } - ys.minOf { it }) * .28f
            var o = FloatArray(N * 2)
            for (j in 0 until N) {
                val w = j.toFloat() / N * PI.toFloat() * 2 - PI.toFloat() / 2
                val r = radius + liquid * (4 * sin(3 * w + ms / 190) + 2.5f * sin(2 * w - ms / 260))
                o[j * 2] = mix(mix(first[j * 2], cx + cos(w) * r, u), last[j * 2], v)
                o[j * 2 + 1] = mix(mix(first[j * 2 + 1], cy + sin(w) * r, u), last[j * 2 + 1], v)
            }
            repeat((liquid * 10).roundToInt()) {
                val s = o
                o = FloatArray(N * 2) { (s[(it + N * 2 - 2) % (N * 2)] + 2 * s[it] + s[(it + 2) % (N * 2)]) / 4 }
            }
            add(o)
            old.contours.drop(1).forEach { shrink(it, 1 - u * 2) }
            to0.contours.drop(1).forEach { shrink(it, ease((v - .65f) / .35f)) }
        }
    }
}
