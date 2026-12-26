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

/** The intro's look, shared by the update and new-version screens. All drawing is in dp. */
abstract class SceneView(context: Context) : View(context) {
    protected val d = resources.displayMetrics.density
    private val face = resources.getFont(R.font.readex)
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face }
    private val image = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val point = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    protected val accent = 0xFF19C39A.toInt()
    private val soft = 0xFFCFFFEC.toInt()

    private class Dot(var x: Float, var y: Float, val size: Int, val phase: Float) { var vx = 0f; var vy = 0f }
    private var dots = emptyList<Dot>()
    private var targets = emptyList<PointF>()
    private var backdrop: Bitmap? = null
    private var small: Bitmap? = null
    private val screen = RectF()
    private var last = 0L
    private var step = 1f
    protected var w = 0f
    protected var h = 0f
    protected var time = 0f
    protected var swirl = 0f
    protected val bottomInset get() = (rootWindowInsets?.systemWindowInsetBottom ?: 0) / d
    protected val topInset get() = (rootWindowInsets?.systemWindowInsetTop ?: 0) / d
    protected var word = ""
        set(v) { field = v; if (w > 0f) targets = shape(v) }

    protected fun ease(t: Float) = 1 - (1 - t.coerceIn(0f, 1f)).pow(4)
    protected fun alpha(c: Int, a: Float) = (c and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)

    override fun onSizeChanged(nw: Int, nh: Int, ow: Int, oh: Int) {
        w = nw / d; h = nh / d; screen.set(0f, 0f, w, h)
        backdrop = paintBackdrop()
        targets = shape(word)
        if (dots.isEmpty()) dots = List(1800) {
            Dot(Random.nextFloat() * w, h * (.1f + Random.nextFloat() * .4f), it % 4, Random.nextFloat() * 6.3f)
        }
    }

    private fun paintBackdrop(): Bitmap {
        val bmp = Bitmap.createBitmap(max(1, w.toInt() * 2), max(1, h.toInt() * 2), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(2f, 2f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        fun fill(s: Shader) { p.shader = s; c.drawRect(0f, 0f, w, h, p) }
        fun oval(x: Float, y: Float, rx: Float, ry: Float, color: Int, stop: Float) =
            fill(RadialGradient(0f, 0f, 1f, intArrayOf(color, color, alpha(color, 0f)), floatArrayOf(0f, stop, 1f), Shader.TileMode.CLAMP)
                .apply { setLocalMatrix(Matrix().apply { setScale(w * rx, h * ry); postTranslate(w * x, h * y) }) })
        fill(LinearGradient(0f, 0f, 0f, h, intArrayOf(0xFF1FBF8F.toInt(), 0xFF0A7A5C.toInt(), 0xFF03291F.toInt(), Color.BLACK),
            floatArrayOf(0f, .25f, .5f, .74f), Shader.TileMode.CLAMP))
        oval(.5f, .29f, .9f, .27f, 0xFF0B8A69.toInt(), .3f)
        oval(.05f, .03f, .75f, .30f, 0xFF2FE0A8.toInt(), 0f)
        oval(.95f, .10f, .70f, .28f, 0xFFD7FFEE.toInt(), 0f)
        fill(LinearGradient(0f, 0f, 0f, h, intArrayOf(0, 0x80000000.toInt(), Color.BLACK), floatArrayOf(.45f, .62f, .8f), Shader.TileMode.CLAMP))
        fill(RadialGradient(w / 2, h * .3f, w * .6f, 0x33000000, 0, Shader.TileMode.CLAMP))
        return bmp
    }

    private fun shape(s: String): List<PointF> {
        val bw = w.toInt(); val bh = (h * .55f).toInt()
        if (bw <= 0 || bh <= 0 || s.isEmpty()) return emptyList()
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = face; fontVariationSettings = "'wght' 700"
            color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = bh * .5f
        }
        val wide = p.measureText(s)
        if (wide > bw * .74f) p.textSize *= bw * .74f / wide
        val cy = bh * .57f
        c.drawText(s, bw / 2f, cy + p.textSize * .36f, p)
        fun spark(x: Float, y: Float, r: Float) = c.drawPath(Path().apply {
            moveTo(x, y - r); quadTo(x, y, x + r, y); quadTo(x, y, x, y + r)
            quadTo(x, y, x - r, y); quadTo(x, y, x, y - r)
        }, p)
        spark(bw * .76f, cy - bh * .25f, bw * .11f); spark(bw * .64f, cy - bh * .32f, bw * .045f)
        spark(bw * .22f, cy + bh * .22f, bw * .07f)
        val px = IntArray(bw * bh)
        bmp.getPixels(px, 0, bw, 0, 0, bw, bh); bmp.recycle()
        val found = ArrayList<PointF>()
        for (y in 0 until bh step 3) for (x in 0 until bw step 3)
            if (px[y * bw + x] ushr 24 > 128) found.add(PointF(x.toFloat(), y.toFloat()))
        found.shuffle()
        return found
    }

    protected fun scatter() = dots.forEach {
        it.vx += (Random.nextFloat() - .5f) * 14; it.vy += (Random.nextFloat() - .5f) * 14
    }

    /** Time only moves while frames are drawn, so the animation never skips ahead in the background. */
    protected fun tick() {
        val now = SystemClock.uptimeMillis()
        val passed = if (last == 0L) 0L else (now - last).coerceIn(0L, 40L)
        last = now
        step = passed / 16.67f
        time += passed / 1000f
    }

    /** lit: part of the shape (from the bottom) that is fully bright. */
    protected fun scene(c: Canvas, lit: Float = 1f) {
        c.drawColor(Color.BLACK)
        backdrop?.let { c.drawBitmap(it, null, screen, image) }
        if (targets.isEmpty()) return
        val damp = .85f.pow(step)
        var high = Float.MAX_VALUE; var low = 0f
        for (q in targets) { high = min(high, q.y); low = max(low, q.y) }
        val from = low - (low - high) * lit
        dots.forEachIndexed { k, p ->
            val q = targets[k % targets.size]
            val angle = p.phase + time * 5f
            val radius = 12f + k % 90
            val tx = q.x + (w / 2 + cos(angle) * radius - q.x) * swirl
            val ty = q.y + (h * .31f + sin(angle) * radius - q.y) * swirl
            p.vx = (p.vx + (tx + sin(time / .7f + p.phase) * 1.3f - p.x) * .014f * step) * damp
            p.vy = (p.vy + (ty + cos(time / .8f + p.phase) * 1.3f - p.y) * .014f * step) * damp
            p.x += p.vx * step; p.y += p.vy * step
            point.strokeWidth = 1.4f + p.size * .65f
            val shine = .72f + .28f * sin(time * 2f + (k % 5) * 1.25f)
            point.color = alpha(if (k % 3 == 0) soft else Color.WHITE, if (lit >= 1f || q.y >= from) shine else .22f)
            c.drawPoint(p.x, p.y, point)
        }
    }

    protected fun label(c: Canvas, s: String, x: Float, y: Float, size: Float, weight: Int, color: Int, align: Paint.Align = Paint.Align.CENTER) {
        text.textSize = size; text.fontVariationSettings = "'wght' $weight"
        text.color = color; text.textAlign = align
        c.drawText(s, x, y, text)
    }

    private fun bar(c: Canvas, from: Float, to: Float, a: Float) {
        paint.color = alpha(accent, a * .25f)
        c.drawRoundRect(w - 29.5f, from, w - 21.5f, to, 4f, 4f, paint)
        paint.color = alpha(Color.WHITE, a)
        c.drawRoundRect(w - 27, from, w - 24, to, 1.5f, 1.5f, paint)
    }

    /** BY HIM, two-tone title and description, anchored above floor. */
    protected fun panel(c: Canvas, first: String, second: String, desc: String, floor: Float, enter: Float) {
        val right = w - 42
        val size = (w * .074f).coerceIn(22f, 28f)
        text.textSize = 13.5f; text.fontVariationSettings = "'wght' 400"
        text.color = alpha(Color.WHITE, .88f * enter); text.textAlign = Paint.Align.LEFT
        val layout = StaticLayout.Builder.obtain(desc, 0, desc.length, text, max(1, (w - 66).toInt()))
            .setTextDirection(TextDirectionHeuristics.RTL).setLineSpacing(0f, 1.3f)
            .setMaxLines(4).setEllipsize(TextUtils.TruncateAt.END).build()
        val descTop = floor - layout.height
        val titleY = descTop - 18
        val rise = (1 - enter) * 24
        c.save(); c.translate(24f, descTop + rise); layout.draw(c); c.restore()
        label(c, first, right, titleY + rise, size, 400, alpha(Color.WHITE, enter), Paint.Align.RIGHT)
        val used = text.measureText("$first ")
        label(c, second, right - used, titleY + rise, size, 700, alpha(soft, enter), Paint.Align.RIGHT)
        bar(c, titleY - size * .9f, floor - 2, enter)
        text.letterSpacing = .24f
        label(c, "BY HIM", right, titleY - 44, 14f, 600, Color.WHITE, Paint.Align.RIGHT)
        text.letterSpacing = 0f
        bar(c, titleY - 55, titleY - 43, 1f)
    }

    protected fun pill(c: Canvas, r: RectF, s: String, fill: Float, a: Float, down: Boolean) {
        val round = r.height() / 2
        paint.color = alpha(Color.WHITE, (if (down) .16f else .08f) * a)
        c.drawRoundRect(r, round, round, paint)
        c.save(); c.clipRect(r.right - r.width() * fill.coerceIn(0f, 1f), r.top, r.right, r.bottom)
        paint.color = alpha(accent, .85f * a); c.drawRoundRect(r, round, round, paint); c.restore()
        label(c, s, r.centerX(), r.centerY() + 5, 15f, 600, alpha(Color.WHITE, a))
    }

    /** Two arcs turning around the number; sweep 0..1 closes the circle. */
    protected fun halo(c: Canvas, sweep: Float, a: Float) {
        val r = w * .44f; val x = w / 2; val y = h * .31f
        paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = 1f; paint.color = alpha(Color.WHITE, .14f * a)
        c.drawCircle(x, y, r, paint)
        paint.strokeWidth = 3.5f; paint.color = alpha(soft, a)
        val turn = time * 70f
        for (k in 0..1) c.drawArc(x - r, y - r, x + r, y + r, turn + k * 180, 12f + 168f * sweep.coerceIn(0f, 1f), false, paint)
        paint.style = Paint.Style.FILL
    }

    /** Shockwave and flash, t seconds after the change. */
    protected fun burst(c: Canvas, t: Float) {
        if (t < 0f || t > 1.2f) return
        val y = h * .31f
        paint.style = Paint.Style.STROKE
        for (k in 0..2) {
            val e = ease((t - k * .12f) / .9f)
            if (e <= 0f) continue
            paint.strokeWidth = 8f * (1 - e) + .5f; paint.color = alpha(soft, 1 - e)
            c.drawCircle(w / 2, y, e * h * .7f, paint)
        }
        paint.style = Paint.Style.FILL
        paint.color = alpha(Color.WHITE, .65f * (1 - t / .45f))
        c.drawRect(0f, 0f, w, h, paint)
    }

    /** Feature cards that slide in one after another. */
    protected fun cards(c: Canvas, items: List<String>, top: Float, since: Float) {
        items.forEachIndexed { k, s ->
            val a = ease((since - k * .16f) / .7f)
            if (a <= 0f) return@forEachIndexed
            val x = (1 - a) * w
            val y = top + k * 54
            paint.color = alpha(Color.WHITE, .09f * a)
            c.drawRoundRect(24 - x, y, w - 24 - x, y + 46, 16f, 16f, paint)
            paint.color = alpha(accent, a)
            c.drawCircle(w - 47 - x, y + 23, 11f, paint)
            label(c, "${k + 1}", w - 47 - x, y + 27, 12f, 700, alpha(Color.WHITE, a))
            text.textSize = 14f
            val line = TextUtils.ellipsize(s, text, w - 108, TextUtils.TruncateAt.END).toString()
            label(c, line, w - 68 - x, y + 28, 14f, 600, alpha(Color.WHITE, a), Paint.Align.RIGHT)
        }
    }

    /** Frosted capsule: redraws what is behind it very small, then stretches it, every frame. */
    protected fun glass(c: Canvas, r: RectF, s: String) {
        val k = 1f / 7
        val bw = (r.width() * k).toInt() + 2; val bh = (r.height() * k).toInt() + 2
        val bmp = small?.takeIf { it.width == bw && it.height == bh }
            ?: Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888).also { small = it }
        val mini = Canvas(bmp)
        mini.scale(k, k); mini.translate(-r.left, -r.top)
        backdrop?.let { mini.drawBitmap(it, null, screen, image) }
        point.color = Color.WHITE; point.strokeWidth = 4f
        for (p in dots) mini.drawPoint(p.x, p.y, point)
        val round = r.height() / 2
        c.save()
        c.clipPath(Path().apply { addRoundRect(r, round, round, Path.Direction.CW) })
        c.drawBitmap(bmp, null, RectF(r.left, r.top, r.left + bw / k, r.top + bh / k), image)
        c.drawColor(0x26FFFFFF)
        c.restore()
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 1f; paint.color = 0x40FFFFFF
        c.drawRoundRect(r, round, round, paint)
        paint.style = Paint.Style.FILL
        label(c, s, r.centerX(), r.centerY() + 5, 13.5f, 600, Color.WHITE)
    }
}
