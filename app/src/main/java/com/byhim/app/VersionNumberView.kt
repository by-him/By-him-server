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

private const val N = 240
/** The page is still dropping in during this time, so the old number waits. */
private const val WAIT = 1100f

/** The big version number; melts from the old version into the new one. */
class VersionNumberView(context: Context) : View(context) {
    /** [path] is the exact font outline, [contours] are its points for morphing. */
    private class Glyph(val path: Path, val contours: List<FloatArray>)

    // Fill only: a stroke on top of the fill draws a white frame around the shapes.
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val path = Path().apply { fillType = Path.FillType.EVEN_ODD }
    private val still = Path()
    private val box = RectF()
    private var boxA = RectF()
    private var boxB = RectF()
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
        boxA = bounds(a); boxB = boxA
        build(5000f); invalidate()
    }

    fun melt(old: String, new: String, onDone: () -> Unit) {
        from = old; to = new
        a = glyphs(old); b = glyphs(new)
        boxA = bounds(a); boxB = bounds(b)
        done = onDone
        start = SystemClock.uptimeMillis()
        build(0f); invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        done?.let {
            val ms = SystemClock.uptimeMillis() - start - WAIT
            build(max(ms, 0f))
            if (ms > 4000f) { done = null; post(it) } else postInvalidateOnAnimation()
        }
        if (box.isEmpty) return
        val s = min(width / box.width(), height / box.height())
        canvas.translate(width / 2f, height / 2f)
        canvas.scale(s, s)
        canvas.translate(-box.centerX(), -box.centerY())
        canvas.drawPath(still, ink)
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
            x += paint.measureText(ch.toString())
            val m = PathMeasure(p, true)
            val found = ArrayList<Pair<Float, FloatArray>>()
            val at = FloatArray(2)
            do {
                val len = m.length
                if (len <= 1f) continue
                val pts = FloatArray(N * 2)
                for (k in 0 until N) {
                    m.getPosTan(len * k / N, at, null)
                    pts[k * 2] = at[0]; pts[k * 2 + 1] = at[1]
                }
                found.add(len to pts)
            } while (m.nextContour())
            Glyph(p, found.sortedByDescending { it.first }.map { it.second })
        }
    }

    private fun bounds(glyphs: List<Glyph>): RectF {
        val all = RectF()
        val one = RectF()
        glyphs.forEach { it.path.computeBounds(one, true); all.union(one) }
        all.inset(-8f, -8f)
        return all
    }

    private fun left(glyph: Glyph) = RectF().also { glyph.path.computeBounds(it, true) }.left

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
        if (s <= .02f) return
        val (x, y) = mid(h)
        add(FloatArray(N * 2) { mix(if (it % 2 == 0) x else y, h[it], s) })
    }

    private fun build(ms: Float) {
        path.rewind(); still.rewind()
        val u = ease((ms - 900) / 1200)
        val v = ease((ms - 2800) / 1200)
        // Slide from the old framing to the new one instead of jumping.
        box.set(mix(boxA.left, boxB.left, u), mix(boxA.top, boxB.top, u),
            mix(boxA.right, boxB.right, u), mix(boxA.bottom, boxB.bottom, u))
        for (i in 0 until max(a.size, b.size)) {
            val old = a.getOrNull(i)
            val new = b.getOrNull(i)
            if (new == null) {
                old?.contours?.firstOrNull()?.let { shrink(it, 1 - u) }
            } else if (old == null) {
                if (v >= 1f) still.addPath(new.path) else new.contours.firstOrNull()?.let { shrink(it, v) }
            } else if (from.getOrNull(i) == to.getOrNull(i)) {
                // An unchanged digit never melts; it only slides if the digits before it changed width.
                still.addPath(new.path, (left(old) - left(new)) * (1 - u), 0f)
            } else if (u <= 0f) {
                still.addPath(old.path)
            } else if (v >= 1f) {
                still.addPath(new.path)
            } else if (old.contours.isNotEmpty() && new.contours.isNotEmpty()) {
                morph(old, new, u, v, ms)
            }
        }
    }

    private fun morph(old: Glyph, new: Glyph, u: Float, v: Float, ms: Float) {
        val main = new.contours[0]
        val first = turn(old.contours[0])
        val last = turn(main)
        val (cx, cy) = mid(main)
        val liquid = u * (1 - v)
        val ys = (0 until N).map { main[it * 2 + 1] }
        val xs = (0 until N).map { main[it * 2] }
        // The drop never gets wider than its digit, or it would run past the frame and be cut off.
        val radius = min((ys.maxOf { it } - ys.minOf { it }) * .28f, (xs.maxOf { it } - xs.minOf { it }) / 2)
        var o = FloatArray(N * 2)
        for (j in 0 until N) {
            val w = j.toFloat() / N * PI.toFloat() * 2 - PI.toFloat() / 2
            val r = radius + liquid * (4 * sin(3 * w + ms / 190) + 2.5f * sin(2 * w - ms / 260))
            o[j * 2] = mix(mix(first[j * 2], cx + cos(w) * r, u), last[j * 2], v)
            o[j * 2 + 1] = mix(mix(first[j * 2 + 1], cy + sin(w) * r, u), last[j * 2 + 1], v)
        }
        var next = FloatArray(N * 2)
        repeat((liquid * 40).roundToInt()) {
            for (k in 0 until N * 2) next[k] = (o[(k + N * 2 - 2) % (N * 2)] + 2 * o[k] + o[(k + 2) % (N * 2)]) / 4
            val t = o; o = next; next = t
        }
        add(o)
        old.contours.drop(1).forEach { shrink(it, 1 - u * 2) }
        new.contours.drop(1).forEach { shrink(it, ease((v - .65f) / .35f)) }
    }
}
