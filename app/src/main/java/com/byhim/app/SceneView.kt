package com.byhim.app

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import kotlin.math.*
import kotlin.random.Random

/** The intro's look plus the slow layered wave, shared by the update and new-version screens. */
abstract class SceneView(context: Context) : View(context) {
    protected val d = resources.displayMetrics.density
    private val face = resources.getFont(R.font.readex)
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face }
    private val image = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val point = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private var backdrop: Bitmap? = null
    private val shapes = HashMap<String, List<FloatArray>>()
    private val screen = RectF()
    private val wavePath = Path()
    private var last = 0L
    protected val glass = Glass()
    protected var w = 0f
    protected var h = 0f
    protected var time = 0f
    protected val accent = 0xFF19C39A.toInt()
    private val soft = 0xFFCFFFEC.toInt()
    protected val bottomInset get() = (rootWindowInsets?.systemWindowInsetBottom ?: 0) / d
    protected val topInset get() = (rootWindowInsets?.systemWindowInsetTop ?: 0) / d

    protected fun ease(t: Float) = 1 - (1 - t.coerceIn(0f, 1f)).pow(3)
    private fun sine(t: Float) = (1 - cos(PI.toFloat() * t.coerceIn(0f, 1f))) / 2
    protected fun alpha(c: Int, a: Float) = (c and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)

    protected fun tick() {
        val now = SystemClock.uptimeMillis()
        if (last != 0L) time += (now - last).coerceIn(0L, 34L) / 1000f
        last = now
    }

    override fun onSizeChanged(nw: Int, nh: Int, ow: Int, oh: Int) {
        w = nw / d; h = nh / d; screen.set(0f, 0f, w, h)
        shapes.clear()
        val bmp = Bitmap.createBitmap(max(1, w.toInt() * 2), max(1, h.toInt() * 2), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.scale(2f, 2f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        fun fill(s: Shader) { p.shader = s; c.drawRect(0f, 0f, w, h, p) }
        fun glow(x: Float, y: Float, r: Float, color: Int) =
            fill(RadialGradient(x, y, max(1f, r), color, alpha(color, 0f), Shader.TileMode.CLAMP))
        fill(LinearGradient(0f, 0f, 0f, h, intArrayOf(0xFF1FBF8F.toInt(), 0xFF0A7A5C.toInt(), 0xFF03291F.toInt(), Color.BLACK),
            floatArrayOf(0f, .25f, .5f, .74f), Shader.TileMode.CLAMP))
        glow(w * .95f, h * .1f, w * .75f, 0xFFD7FFEE.toInt())
        glow(w * .05f, h * .03f, w * .8f, 0xFF2FE0A8.toInt())
        backdrop = bmp
    }

    /** Dots of a word: x, y, random phase. */
    private fun shape(s: String): List<FloatArray> = shapes.getOrPut(s) {
        val bw = max(1, w.toInt()); val bh = max(1, (h * .55f).toInt())
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = face; fontVariationSettings = "'wght' 700"
            color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = bh * .5f
        }
        val wide = p.measureText(s)
        if (wide > bw * .72f) p.textSize *= bw * .72f / wide
        val cy = bh * .55f
        c.drawText(s, bw / 2f, cy + p.textSize * .36f, p)
        fun spark(x: Float, y: Float, r: Float) = c.drawPath(Path().apply {
            moveTo(x, y - r); quadTo(x, y, x + r, y); quadTo(x, y, x, y + r)
            quadTo(x, y, x - r, y); quadTo(x, y, x, y - r)
        }, p)
        spark(bw * .76f, cy - bh * .24f, bw * .11f); spark(bw * .63f, cy - bh * .3f, bw * .045f)
        spark(bw * .22f, cy + bh * .2f, bw * .07f)
        val px = IntArray(bw * bh)
        bmp.getPixels(px, 0, bw, 0, 0, bw, bh); bmp.recycle()
        val random = Random(7)
        val found = ArrayList<FloatArray>()
        for (y in 0 until bh step 4) for (x in 0 until bw step 4)
            if (px[y * bw + x] ushr 24 > 128)
                found.add(floatArrayOf(x + random.nextFloat() * 3 - 1.5f, y + random.nextFloat() * 3 - 1.5f, random.nextFloat() * 6.3f))
        found
    }

    protected fun label(c: Canvas, s: String, x: Float, y: Float, size: Float, weight: Int, color: Int, align: Paint.Align = Paint.Align.CENTER) {
        text.textSize = size; text.fontVariationSettings = "'wght' $weight"
        text.color = color; text.textAlign = align
        c.drawText(s, x, y, text)
    }

    /** One full screen. form: 0 scattered dots and hidden text, 1 settled. */
    protected fun page(c: Canvas, word: String, title: String, body: String, form: Float, floor: Float) {
        backdrop?.let { c.drawBitmap(it, null, screen, image) }
        shape(word).forEachIndexed { k, q ->
            val e = ease(form * 1.5f - (k % 17) / 34f)
            val far = (1 - e) * 90
            val x = q[0] + sin(time * 1.3f + q[2]) * 1.3f + cos(q[2] * 3) * far
            val y = q[1] + cos(time * 1.1f + q[2]) * 1.3f + sin(q[2] * 3) * far
            point.strokeWidth = 2f + (k % 4) * .6f
            point.color = alpha(if (k % 3 == 0) soft else Color.WHITE, (.72f + .28f * sin(time * 2f + q[2])) * e)
            c.drawPoint(x, y, point)
        }
        val a = ease(form * 1.4f - .25f); val rise = (1 - a) * 26
        val right = w - 42
        text.textSize = 14f; text.fontVariationSettings = "'wght' 400"
        text.color = alpha(Color.WHITE, .86f * a); text.textAlign = Paint.Align.LEFT
        val layout = StaticLayout.Builder.obtain(body, 0, body.length, text, max(1, (w - 66).toInt()))
            .setTextDirection(TextDirectionHeuristics.RTL).setLineSpacing(0f, 1.45f)
            .setMaxLines(4).setEllipsize(TextUtils.TruncateAt.END).build()
        val top = floor - layout.height
        val titleY = top - 18
        c.save(); c.translate(24f, top + rise); layout.draw(c); c.restore()
        label(c, title, right, titleY + rise, (w * .074f).coerceIn(22f, 28f), 700, alpha(soft, a), Paint.Align.RIGHT)
        text.letterSpacing = .24f
        label(c, "BY HIM", right, titleY - 44 + rise, 14f, 600, alpha(Color.WHITE, a), Paint.Align.RIGHT)
        text.letterSpacing = 0f
        for ((from, to) in listOf(titleY - 55 to titleY - 43, titleY - 24 to floor - 2)) {
            paint.color = alpha(accent, .25f * a); c.drawRoundRect(w - 29.5f, from + rise, w - 21.5f, to + rise, 4f, 4f, paint)
            paint.color = alpha(Color.WHITE, a); c.drawRoundRect(w - 27, from + rise, w - 24, to + rise, 1.5f, 1.5f, paint)
        }
    }

    protected fun pill(c: Canvas, r: RectF, s: String, fill: Float, a: Float, down: Boolean) {
        val round = r.height() / 2
        paint.color = alpha(Color.WHITE, (if (down) .16f else .09f) * a)
        c.drawRoundRect(r, round, round, paint)
        c.save(); c.clipRect(r.right - r.width() * fill.coerceIn(0f, 1f), r.top, r.right, r.bottom)
        paint.color = alpha(accent, .85f * a); c.drawRoundRect(r, round, round, paint); c.restore()
        label(c, s, r.centerX(), r.centerY() + 5, 15f, 600, alpha(Color.WHITE, a))
    }

    private val layerH get() = h + 260
    private fun layerTop(p: Float, k: Int) = h + 100 - sine((p - k * .07f) / .79f) * (2 * h + 560)
    private fun edge(t: Float) { wavePath.cubicTo(w * .57f, t - 70, w * .27f, t + 110, 0f, t + 90) }

    /** Wave progress at which the darkest layer covers the whole screen. */
    protected val covered get() = acos(1 - 2 * (h + 230) / (2 * h + 560)) / PI.toFloat() * .79f + .21f

    /** Four layers rising as one motion; next is drawn only under the last one. */
    protected fun wave(c: Canvas, p: Float, next: ((Canvas) -> Unit)?) {
        if (p <= 0f) return
        intArrayOf(0xFF2FE0A8.toInt(), 0xFF19C39A.toInt(), 0xFF0B8A69.toInt(), 0xFF03291F.toInt()).forEachIndexed { k, color ->
            val t = layerTop(p, k); val low = t + layerH
            wavePath.reset(); wavePath.moveTo(w, t - 90); edge(t)
            wavePath.lineTo(0f, low + 90)
            wavePath.cubicTo(w * .27f, low + 110, w * .57f, low - 70, w, low - 90); wavePath.close()
            paint.color = color; c.drawPath(wavePath, paint)
            wavePath.reset(); wavePath.moveTo(w, t - 90); edge(t)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.4f; paint.color = 0x55FFFFFF
            c.drawPath(wavePath, paint); paint.style = Paint.Style.FILL
        }
        val cut = layerTop(p, 3) + layerH
        if (next != null && cut - 90 < h) {
            val clip = Path().apply {
                moveTo(w, cut - 90); cubicTo(w * .57f, cut - 70, w * .27f, cut + 110, 0f, cut + 90)
                lineTo(0f, h + 200); lineTo(w, h + 200); close()
            }
            c.save(); c.clipPath(clip); next(c); c.restore()
        }
    }

    /** The top-left capsule, blurring everything the scene draws behind it. */
    protected fun chip(c: Canvas, r: RectF, s: String, scene: (Canvas) -> Unit) {
        val y = max(topInset, 28f) + 12
        r.set(20f, y, 92f, y + 34)
        glass.draw(c, r, 1f, scene)
        label(c, s, r.centerX(), r.centerY() + 4.5f, 13f, 600, Color.WHITE)
    }
}
