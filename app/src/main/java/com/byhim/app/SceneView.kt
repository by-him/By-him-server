package com.byhim.app

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.view.View
import kotlin.math.*

/** Light screen shared by update and new-version: flat background, big clear text, two-layer wave. */
abstract class SceneView(context: Context) : View(context) {
    protected val d = resources.displayMetrics.density
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = resources.getFont(R.font.readex) }
    private val bodyPaint = TextPaint(text)
    private val back = Paint(Paint.DITHER_FLAG)
    private val layouts = HashMap<String, StaticLayout>()
    private val path = Path()
    private val clip = Path()
    private var last = 0L
    private val glass = Glass()
    protected var w = 0f
    protected var h = 0f
    protected var time = 0f
    protected val accent = 0xFF19C39A.toInt()
    protected val bottomInset get() = (rootWindowInsets?.systemWindowInsetBottom ?: 0) / d
    private val topInset get() = (rootWindowInsets?.systemWindowInsetTop ?: 0) / d

    protected fun tick() {
        val now = SystemClock.uptimeMillis()
        if (last != 0L) time += (now - last).coerceIn(0L, 34L) / 1000f
        last = now
    }

    override fun onSizeChanged(nw: Int, nh: Int, ow: Int, oh: Int) {
        w = nw / d; h = nh / d
        layouts.clear()
        back.shader = LinearGradient(0f, 0f, 0f, h,
            intArrayOf(0xFF0B6B50.toInt(), 0xFF04251B.toInt(), Color.BLACK), floatArrayOf(0f, .45f, .85f), Shader.TileMode.CLAMP)
    }

    protected fun label(c: Canvas, s: String, x: Float, y: Float, size: Float, weight: Int, color: Int, align: Paint.Align = Paint.Align.CENTER) {
        text.textSize = size; text.fontVariationSettings = "'wght' $weight"
        text.color = color; text.textAlign = align
        c.drawText(s, x, y, text)
    }

    protected fun page(c: Canvas, number: String, title: String, body: String, floor: Float) {
        c.drawRect(0f, 0f, w, h, back)
        label(c, number, w / 2, h * .3f, w * .24f, 700, Color.WHITE)
        val layout = layouts.getOrPut(body) {
            bodyPaint.textSize = 16f; bodyPaint.fontVariationSettings = "'wght' 500"; bodyPaint.color = Color.WHITE
            StaticLayout.Builder.obtain(body, 0, body.length, bodyPaint, max(1, (w - 56).toInt()))
                .setTextDirection(TextDirectionHeuristics.RTL).setLineSpacing(0f, 1.5f).setMaxLines(5).build()
        }
        val top = floor - layout.height
        c.save(); c.translate(28f, top); layout.draw(c); c.restore()
        label(c, title, w - 28, top - 22, 28f, 700, Color.WHITE, Paint.Align.RIGHT)
        label(c, "BY HIM", w - 28, top - 62, 13f, 700, accent, Paint.Align.RIGHT)
    }

    protected fun pill(c: Canvas, r: RectF, s: String, fill: Float) {
        val round = r.height() / 2
        paint.color = 0xFF1C2521.toInt(); c.drawRoundRect(r, round, round, paint)
        c.save(); c.clipRect(r.right - r.width() * fill.coerceIn(0f, 1f), r.top, r.right, r.bottom)
        paint.color = 0xFF0F8F6C.toInt(); c.drawRoundRect(r, round, round, paint); c.restore()
        label(c, s, r.centerX(), r.centerY() + 6, 16f, 700, Color.WHITE)
    }

    private fun sine(t: Float) = (1 - cos(PI.toFloat() * t.coerceIn(0f, 1f))) / 2
    private fun layerTop(p: Float, k: Int) = h + 100 - sine((p - k * .1f) / .9f) * (2 * h + 560)

    /** Wave progress at which the dark layer covers the screen. */
    protected val covered get() = acos(1 - 2 * (h + 230) / (2 * h + 560)) / PI.toFloat() * .9f + .1f

    private fun top(out: Path, y: Float) {
        out.moveTo(w, y - 90); out.cubicTo(w * .57f, y - 70, w * .27f, y + 110, 0f, y + 90)
    }

    protected fun wave(c: Canvas, p: Float, next: ((Canvas) -> Unit)?) {
        if (p <= 0f) return
        for (k in 0..1) {
            val y = layerTop(p, k); val low = y + h + 260
            path.reset(); top(path, y)
            path.lineTo(0f, low + 90)
            path.cubicTo(w * .27f, low + 110, w * .57f, low - 70, w, low - 90); path.close()
            paint.color = if (k == 0) accent else 0xFF04251B.toInt()
            c.drawPath(path, paint)
        }
        val cut = layerTop(p, 1) + h + 260
        if (next != null && cut - 90 < h) {
            clip.reset(); top(clip, cut)
            clip.lineTo(0f, h + 200); clip.lineTo(w, h + 200); clip.close()
            c.save(); c.clipPath(clip); next(c); c.restore()
        }
    }

    /** Capsule that blurs only the background and wave behind it (cheap). */
    protected fun chip(c: Canvas, r: RectF, s: String, p: Float) {
        val y = max(topInset, 28f) + 12
        r.set(20f, y, 92f, y + 34)
        glass.draw(c, r, 1f) { m -> m.drawRect(0f, 0f, w, h, back); wave(m, p, null) }
        label(c, s, r.centerX(), r.centerY() + 5, 14f, 700, Color.WHITE)
    }
}
