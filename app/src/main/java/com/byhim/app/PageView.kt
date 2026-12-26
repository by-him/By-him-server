package com.byhim.app

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.text.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.*
import kotlin.random.Random

private class Drop(var x: Float, var y: Float) {
    var vx = 0f; var vy = 0f
    val o = Random.nextFloat() * 7
}

/** Native port of the old update page. All units are dp, same numbers as the CSS. */
open class PageView(context: Context) : View(context) {
    var onPrimary: () -> Unit = {}
    var onSecondary: () -> Unit = {}
    var onOpened: () -> Unit = {}
    var state = UpdateView.State.AVAILABLE
        set(v) { field = v; invalidate() }
    var fraction = 0f
        set(v) { field = v; invalidate() }
    var detail = ""
        set(v) { field = v; invalidate() }
    var toVersion = ""
        set(v) { if (field != v) { field = v; rebuild = true; invalidate() } }
    var changelog = ""
        set(v) { field = v; invalidate() }
    protected var fromVersion = ""
    protected var done = false

    private val d = resources.displayMetrics.density
    private val face = resources.getFont(R.font.readex)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val faces = HashMap<Int, TextPaint>()
    private val hits = ArrayList<Pair<RectF, () -> Unit>>()
    private var w = 0f; private var h = 0f; private var top0 = 0f; private var bot = 0f
    private var born = 0L; private var openedAt = 0L; private var sheetAt = 0L; private var shakeAt = 0L
    private var paged = false; private var agreed = false; private var sheet = false
    private var scrolled = 0f; private var maxScroll = 0f
    private var downX = 0f; private var downY = 0f; private var lastY = 0f
    private var held = false; private var finger: PointF? = null
    private var ty = 0f; private var zoom = 1f; private var canvasH = 0f

    // الرقم
    private var rebuild = true
    private var fixedPts = emptyList<PointF>(); private var a = emptyList<PointF>(); private var b = emptyList<PointF>()
    private var fixed = emptyList<Drop>(); private var moving = emptyList<Drop>()
    private var mask: Bitmap? = null
    private val sprite = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).also { bmp ->
        // قرص نصف قطره 5 بعد Gaussian blur بقيمة 4.5 (نفس فلتر goo)
        val s2 = 2 * 4.5f * 4.5f
        for (y in 0 until 32) for (x in 0 until 32) {
            var sum = 0f
            for (i in -10..10) for (j in -10..10) {
                val u = i / 2f; val v = j / 2f
                if (u * u + v * v <= 25) sum += exp(-((x - 15.5f - u).pow(2) + (y - 15.5f - v).pow(2)) / s2)
            }
            bmp.setPixel(x, y, Color.argb((sum * .25f / (PI.toFloat() * s2) * 255).toInt().coerceIn(0, 255), 255, 255, 255))
        }
    }

    private fun matrix(r: Float, g: Float, bl: Float, gain: Float, offset: Float) = ColorMatrixColorFilter(floatArrayOf(
        0f, 0f, 0f, 0f, r, 0f, 0f, 0f, 0f, g, 0f, 0f, 0f, 0f, bl, 0f, 0f, 0f, gain, offset))
    private val goo = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = matrix(255f, 255f, 255f, 24f, -2550f) }
    private val shadow = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = matrix(0f, 0f, 0f, .7f, -20f) }
    private val tint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN) }

    private fun now() = SystemClock.uptimeMillis()
    private fun since(t: Long) = (now() - t) / 1000f
    private fun ease(t: Float) = 1 - (1 - t.coerceIn(0f, 1f)).pow(3)
    private fun spring(t: Float): Float { val u = t.coerceIn(0f, 1f) - 1; return 1 + 2f * u * u * u + u * u }
    private fun lerp(x: Float, y: Float, t: Float) = x + (y - x) * t
    private fun argb(c: Long, a: Float = 1f) = ((((c ushr 24) * a.coerceIn(0f, 1f)).toInt() shl 24) or (c.toInt() and 0xFFFFFF))

    private fun font(size: Float, weight: Int) = faces.getOrPut(weight) {
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; fontVariationSettings = "'wght' $weight" }
    }.also { it.textSize = size; it.shader = null; it.textAlign = Paint.Align.LEFT; it.isUnderlineText = false }

    private fun layout(s: String, width: Float, size: Float, weight: Int, color: Int, center: Boolean, spacing: Float): StaticLayout {
        val p = TextPaint(font(size, weight)).apply { this.color = color }
        return StaticLayout.Builder.obtain(s, 0, s.length, p, max(1f, width).toInt())
            .setAlignment(if (center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.RTL).setLineSpacing(0f, spacing).build()
    }

    /** Draws wrapped text and returns its height. */
    private fun text(c: Canvas, s: String, x: Float, y: Float, width: Float, size: Float, weight: Int, color: Int,
                     center: Boolean = true, spacing: Float = 1.2f): Float {
        val l = layout(s, width, size, weight, color, center, spacing)
        c.save(); c.translate(x, y); l.draw(c); c.restore()
        return l.height.toFloat()
    }

    private fun box(c: Canvas, r: RectF, radius: Float, fill: Int, stroke: Int = 0, shader: Shader? = null) {
        paint.style = Paint.Style.FILL; paint.shader = shader; paint.color = if (shader != null) Color.BLACK else fill
        c.drawRoundRect(r, radius, radius, paint); paint.shader = null
        if (stroke != 0) {
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 1f; paint.color = stroke
            c.drawRoundRect(r, radius, radius, paint); paint.style = Paint.Style.FILL
        }
    }

    private fun button(c: Canvas, r: RectF, label: String, size: Float, weight: Int, color: Int, fill: Int,
                       shader: Shader? = null, action: (() -> Unit)?) {
        c.save()
        if (action != null && held && r.contains(downX, downY)) c.scale(.97f, .97f, r.centerX(), r.centerY())
        if (fill != 0 || shader != null) box(c, r, r.height() / 2, fill, 0, shader)
        val l = layout(label, r.width(), size, weight, color, true, 1f)
        c.translate(r.left, r.centerY() - l.height / 2f); l.draw(c); c.restore()
        if (action != null) hits.add(r to action)
    }

    private fun sample(s: String, x: Float, size: Float, cw: Int, ch: Int): List<PointF> {
        if (s.isEmpty()) return emptyList()
        val bmp = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
        val p = font(size, 700).apply { this.color = Color.WHITE }
        Canvas(bmp).drawText(s, x, ch * .58f - (p.ascent() + p.descent()) / 2, p)
        val out = ArrayList<PointF>()
        for (j in 0 until ch step 6) for (i in 0 until cw step 6)
            if (Color.alpha(bmp.getPixel(i, j)) > 128) out.add(PointF(i.toFloat(), j.toFloat()))
        bmp.recycle()
        return out
    }

    private fun build() {
        val cw = w.toInt(); val ch = canvasH.toInt()
        if (cw <= 0 || ch <= 0 || toVersion.isEmpty()) return
        rebuild = false
        val to = toVersion; val from = if (done) fromVersion else to
        var n = 0
        while (n < from.length && n < to.length && from[n] == to[n]) n++
        if (n == from.length && n == to.length) n = max(0, n - 1)
        var size = min(ch * .64f, cw * .66f)
        fun widest() = max(font(size, 700).measureText(from), font(size, 700).measureText(to))
        size *= min(1f, cw * .9f / max(1f, widest()))
        val start = (cw - widest()) / 2
        val head = to.take(n)
        val x = start + font(size, 700).measureText(head)
        fixedPts = sample(head, start, size, cw, ch)
        a = sample(from.drop(n), x, size, cw, ch); b = sample(to.drop(n), x, size, cw, ch)
        if (a.isEmpty()) a = b
        if (b.isEmpty()) b = a
        fixed = fixedPts.map { Drop(it.x, it.y) }
        moving = if (a.isEmpty()) emptyList() else List(max(a.size, b.size)) { Drop(a[it % a.size].x, a[it % a.size].y) }
        mask?.recycle()
        mask = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
    }

    private fun move(q: Drop, x: Float, y: Float, k: Float) {
        q.vx = (q.vx + (x - q.x) * k) * .86f; q.vy = (q.vy + (y - q.y) * k) * .86f
        finger?.let {
            val dx = q.x - it.x; val dy = q.y - it.y; val r = max(1f, hypot(dx, dy))
            if (r < 60) { val f = (60 - r) / 60 * 4.5f; q.vx += dx / r * f; q.vy += dy / r * f }
        }
        q.x += q.vx; q.y += q.vy
    }

    private fun number(c: Canvas, age: Float) {
        if (rebuild) build()
        val m = mask ?: return
        if (fixed.isEmpty() && moving.isEmpty()) return
        m.eraseColor(0)
        val mc = Canvas(m)
        var hi = canvasH; var lo = 0f
        (fixedPts + a).forEach { hi = min(hi, it.y); lo = max(lo, it.y) }
        fixed.forEachIndexed { i, q -> move(q, fixedPts[i].x, fixedPts[i].y, .022f); mc.drawBitmap(sprite, q.x - 16, q.y - 16, null) }
        val cx = a.map { it.x }.average().toFloat(); val cy = a.map { it.y }.average().toFloat()
        val swirl = if (done && age in 0f..2.6f) sin(min(1f, age / 2.6f) * PI.toFloat()) else 0f
        val level = lo - (lo - hi) * fraction
        val t = now() % 1_000_000
        moving.forEachIndexed { i, q ->
            var x = a[i % a.size].x; var y = a[i % a.size].y
            if (done) {
                val p = ((age - .9f - q.o * .06f) / .9f).coerceIn(0f, 1f); val e = p * p * (3 - 2 * p)
                x = lerp(x, b[i % b.size].x, e); y = lerp(y, b[i % b.size].y, e)
                val s = swirl * (1 - e * .4f); val angle = age * 3.4f + q.o
                val nx = x + (cx - x) * s * .55f + cos(angle + y / 26) * 26 * s
                y += (cy - y) * s * .55f + sin(angle * 1.3f + x / 22) * 30 * s
                x = nx
            } else if (state == UpdateView.State.DOWNLOADING && fraction > 0 && abs(q.y - level) < 14) {
                x += sin(t / 120f + q.o) * 3; y += cos(t / 150f + x / 14) * 5
            }
            move(q, x, y, .028f); mc.drawBitmap(sprite, q.x - 16, q.y - 16, null)
        }
        c.save()
        c.translate(0f, ty); c.scale(zoom, zoom, w / 2, canvasH * .58f)
        c.drawBitmap(m, 0f, 18f, shadow)
        c.saveLayer(0f, 0f, w, canvasH, null)
        c.drawBitmap(m, 0f, 0f, goo)
        tint.shader = LinearGradient(0f, hi, 0f, lo, Color.WHITE, argb(0xFFB7C6FF), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, canvasH, tint)
        c.restore(); c.restore()
    }

    private fun background(c: Canvas) {
        paint.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(argb(0xFF2D5BFF), argb(0xFF1B2F8F), argb(0xFF0A0F2B), argb(0xFF05081A)),
            floatArrayOf(0f, .3f, .6f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = RadialGradient(0f, 0f, 1f, argb(0xFF5D7FFF), argb(0x005D7FFF), Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(w * .9f * .7f, h * .45f * .7f); postTranslate(w * .8f, h * .06f) })
        }
        c.drawRect(0f, 0f, w, h, paint); paint.shader = null
    }

    override fun onDraw(c: Canvas) {
        if (born == 0L) born = now()
        @Suppress("DEPRECATION")
        rootWindowInsets?.let { top0 = it.systemWindowInsetTop / d; bot = it.systemWindowInsetBottom / d }
        w = width / d; h = height / d
        val small = h <= 700
        val ch = h * if (small) .46f else .6f
        if (ch != canvasH) { canvasH = ch; rebuild = true }
        hits.clear()
        c.save(); c.scale(d, d)
        if (done && !paged) { paged = true; openedAt = now() - 900 }
        val open = if (openedAt == 0L) -1f else since(openedAt)
        if (!paged && open >= .9f) {
            paged = true; onOpened()
            if (rebuild) build()
            (fixed + moving).forEach { it.x += (Random.nextFloat() - .5f) * 160; it.y += 80 + Random.nextFloat() * 120 }
        }
        if (paged) page(c, open - .9f, small) else ask(c, small)
        if (!done && open in 0f..1.8f) wipe(c, open)
        if (!done && state == UpdateView.State.INSTALLING) {
            paint.color = Color.BLACK; c.drawRect(0f, 0f, w, h, paint)
            text(c, "أندرويد بيثبّت النسخة…", 0f, h / 2 - 10, w, 14f, 400, argb(0xFF8A8A95))
            hits.clear()
        }
        c.restore()
        postInvalidateOnAnimation()
    }

    private fun wipe(c: Canvas, t: Float) {
        listOf(0xFF05081AL, 0xFF1B2F8FL, 0xFF2D5BFFL).forEachIndexed { i, color ->
            val rise = ease((t - i * .13f) / .5f)
            val leave = ease((t - .9f - (2 - i) * .09f) / .55f)
            if (rise > 0) { paint.color = argb(color); c.drawRect(0f, h * (1 - rise) - h * 1.01f * leave, w, h - h * 1.01f * leave, paint) }
        }
    }

    private fun lines() = changelog.split('\n', '|').map { it.trim() }.filter { it.isNotEmpty() }

    private fun ask(c: Canvas, small: Boolean) {
        val t = since(born) - .1f
        paint.color = argb(0x9905081A, t / .5f); c.drawRect(0f, 0f, w, h, paint)
        val cw = min(440f, w - 24); val x = (w - cw) / 2
        val stage = if (small) 130f else 200f
        val title = lines().firstOrNull() ?: "تحديث جديد"
        val briefH = min(layout(title, cw - 28, 13.5f, 400, 0, true, 1.2f).height.toFloat(), 54f)
        val height = 10 + stage + 20 + 34 + 12 + briefH + 14 + 58 + 40 + 14
        val y = h - 12 - bot - height + (height + 40) * (1 - spring(t / .8f))
        val r = RectF(x, y, x + cw, y + height)
        box(c, r, 40f, argb(0xF2141D52))
        box(c, r, 40f, 0, argb(0x30FFFFFF), LinearGradient(x, y, x + cw * .4f, y + height,
            intArrayOf(argb(0x30FFFFFF), argb(0x0AFFFFFF), argb(0x262D5BFF)), floatArrayOf(0f, .4f, 1f), Shader.TileMode.CLAMP))
        val s = RectF(x + 14, y + 10, x + cw - 14, y + 10 + stage)
        box(c, s, 30f, 0, 0, RadialGradient(s.centerX(), s.centerY(), s.width() * .6f, argb(0x992D5BFF), argb(0x1F2D5BFF), Shader.TileMode.CLAMP))
        c.save(); c.clipPath(Path().apply { addRoundRect(s, 30f, 30f, Path.Direction.CW) })
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 1f
        for (i in 0..2) {
            val k = ((since(born) + i * 1.2f) % 3.6f) / 3.6f
            paint.color = argb(0x70FFFFFF, 1 - k); c.drawCircle(s.centerX(), s.centerY(), 60 * lerp(.7f, 3.2f, k), paint)
        }
        paint.style = Paint.Style.FILL
        val big = font(if (small) 84f else 128f, 700).apply {
            textAlign = Paint.Align.CENTER
            textSize *= min(1f, (s.width() - 16) / max(1f, measureText(toVersion)))
            color = Color.BLACK
            shader = LinearGradient(0f, s.centerY() - textSize * .3f, 0f, s.centerY() + textSize * .5f, Color.WHITE, argb(0x20FFFFFF), Shader.TileMode.CLAMP)
        }
        c.drawText(toVersion, s.centerX(), s.centerY() - (big.ascent() + big.descent()) / 2, big)
        c.restore()
        var py = s.bottom + 20
        text(c, "نسخة جديدة وصلت", x, py, cw, 23f, 700, Color.WHITE); py += 34 + 6
        c.save(); c.clipRect(x, py, x + cw, py + briefH)
        text(c, title, x + 14, py, cw - 28, 13.5f, 400, argb(0xFFD5DCFA)); c.restore()
        py += briefH + 6 + 14
        button(c, RectF(x + 14, py, x + cw - 14, py + 58), "شوف الجديد", 15f, 700, argb(0xFF0A0F2B), Color.WHITE) {
            if (openedAt == 0L) { openedAt = now() }
        }
        py += 58
        button(c, RectF(x + 14, py, x + cw - 14, py + 40), "بعدين", 15f, 300, argb(0xA0FFFFFF), 0) { onSecondary() }
    }

    private fun page(c: Canvas, age: Float, small: Boolean) {
        background(c)
        val revealAfter = if (done) 6.1f else 3f
        val u = age - revealAfter
        val k = ease(u / 1.3f)
        ty = lerp(h * if (small) .10f else .13f, -h * if (small) .07f else .16f, k)
        zoom = lerp(1f, if (small) .55f else .6f, k)
        number(c, age - 1f)
        if (u < 0) {
            if (done) text(c, "بنجهّزلك الجديد…", 0f, h * .78f - 20, w, 15f, 400, argb(0xFFB9C8FF))
            else text(c, "المس الرقم", 0f, h * if (small) .66f else .7f, w, 12f, 400, argb(0x80FFFFFF))
        } else info(c, u, small)
        val busy = state == UpdateView.State.CHECKING || state == UpdateView.State.VERIFYING || state == UpdateView.State.INSTALLING
        if (done || !busy) {
            val label = if (done) "تخطي" else if (state == UpdateView.State.DOWNLOADING) "إلغاء" else "لاحقًا"
            val cw = font(13.5f, 700).measureText(label) + 40
            val r = RectF(20f, top0 + 14, 20 + cw, top0 + 50)
            box(c, r, 18f, argb(0x1FFFFFFF), argb(0x40FFFFFF))
            button(c, r, label, 13.5f, 700, Color.WHITE, 0) { onSecondary() }
        }
        if (sheet || since(sheetAt) < .45f) terms(c)
    }

    private fun appear(c: Canvas, u: Float, delay: Float, r: RectF, content: () -> Unit) {
        val t = (u - delay) / .6f
        if (t <= 0) return
        c.saveLayerAlpha(r.left, r.top - 30, r.right, r.bottom + 60, (ease(t) * 255).toInt())
        c.translate(0f, 22 * (1 - spring(t)))
        content()
        c.restore()
    }

    private fun info(c: Canvas, u: Float, small: Boolean) {
        val all = lines()
        var y = top0 + h * if (small) .27f else .30f
        val end = h - 146 - bot
        val tagText = "الإصدار $toVersion"
        val tw = font(12.5f, 400).measureText(tagText) + 34
        val tagBox = RectF((w - tw) / 2, y, (w + tw) / 2, y + 32)
        appear(c, u, .55f, tagBox) {
            box(c, tagBox, 16f, argb(0x2E2D5BFF), argb(0x409DB2FF))
            text(c, tagText, tagBox.left, y + 6, tw, 12.5f, 400, argb(0xFFB9C8FF))
        }
        y += 32 + if (small) 6 else 10
        val heading = all.firstOrNull() ?: "تحديث جديد"
        val size = if (small) 20f else 25f
        val hh = layout(heading, w - 40, size, 700, 0, true, 1.2f).height.toFloat()
        appear(c, u, .68f, RectF(20f, y, w - 20, y + hh)) { text(c, heading, 20f, y, w - 40, size, 700, Color.WHITE) }
        y += hh + if (small) 10 else 14

        val rowSize = if (small) 13f else 14f
        val pad = if (small) 8f else 12f
        val top = y
        var total = 0f
        c.save(); c.clipRect(0f, top, w, max(top, end))
        y -= scrolled
        all.drop(1).ifEmpty { listOf("تحسينات وإصلاحات") }.forEachIndexed { i, line ->
            val tl = layout(line, w - 40 - 28 - 42, rowSize, 400, argb(0xFFE4E9FF), false, 1.3f)
            val rh = max(30f, tl.height.toFloat()) + pad * 2
            val r = RectF(20f, y, w - 20, y + rh)
            appear(c, u, .85f + i * .13f, r) {
                box(c, r, 20f, 0, argb(0x1FFFFFFF), LinearGradient(r.left, r.top, r.right, r.bottom, argb(0x18FFFFFF), argb(0x08FFFFFF), Shader.TileMode.CLAMP))
                val badge = RectF(r.right - 44, r.centerY() - 15, r.right - 14, r.centerY() + 15)
                box(c, badge, 11f, 0, 0, LinearGradient(badge.left, badge.top, badge.right, badge.bottom,
                    intArrayOf(argb(0xFF6F8CFF), argb(0xFF2D5BFF), argb(0xFF1B2F8F)), null, Shader.TileMode.CLAMP))
                text(c, "${i + 1}", badge.left, badge.top + 6, 30f, 13f, 700, Color.WHITE)
                c.save(); c.translate(r.left + 14, r.centerY() - tl.height / 2f); tl.draw(c); c.restore()
            }
            y += rh + 9; total += rh + 9
        }
        c.restore()
        maxScroll = max(0f, total - 9 - (end - top))

        appear(c, u, .9f, RectF(0f, h - 150 - bot, w, h - bot)) { footer(c) }
    }

    private fun footer(c: Canvas) {
        val s = state
        if (!done && s == UpdateView.State.AVAILABLE) {
            val shake = since(shakeAt) / .45f
            val dx = if (shake < 1f) -sin(shake * 2 * PI.toFloat()) * 10 else 0f
            val y = h - 102 - bot - 30
            val p = font(13f, 400)
            val w1 = p.measureText("أوافق على"); val w2 = font(13f, 700).measureText("الشروط والأحكام")
            var x = (w + 22 + 9 + w1 + 9 + w2) / 2 + dx
            val check = RectF(x - 22, y + 4, x, y + 26)
            box(c, check, 7f, if (agreed) argb(0xFF2D5BFF) else 0, argb(if (agreed) 0xFF2D5BFF else 0xFF9DB2FF))
            if (agreed) text(c, "✓", check.left, check.top + 2, 22f, 13f, 700, Color.WHITE)
            x -= 31
            text(c, "أوافق على", x - w1, y + 4, w1 + 2, 13f, 400, argb(0xFFC3CCEE))
            hits.add(RectF(x - w1, y - 6, check.right + 6, y + 36) to { agreed = !agreed })
            x -= w1 + 9
            font(13f, 700).apply { color = argb(0xFF9DB2FF); isUnderlineText = true; c.drawText("الشروط والأحكام", x - w2, y + 20, this) }
            hits.add(RectF(x - w2 - 6, y - 6, x, y + 36) to { sheet = true; sheetAt = now() })
        }
        val note = if (done) "" else if (s == UpdateView.State.PERMISSION) "اسمح لـ BY HIM يثبّت التطبيقات وارجع هنا."
            else if (s == UpdateView.State.DOWNLOADING || s == UpdateView.State.FAILED) detail else ""
        text(c, note, 24f, h - 100 - bot - 18, w - 48, 13f, 400, argb(0xFFC3CCEE))

        val percent = (fraction * 100).roundToInt()
        val label = if (done) "يلا نخش" else when (s) {
            UpdateView.State.AVAILABLE -> "حمّل النسخة"
            UpdateView.State.CHECKING -> "بنجيب آخر نسخة…"
            UpdateView.State.DOWNLOADING -> "جاري التنزيل $percent%"
            UpdateView.State.VERIFYING -> "بنتأكد من الملف…"
            UpdateView.State.PERMISSION -> "افتح الإعدادات"
            UpdateView.State.READY -> "ثبّت النسخة"
            UpdateView.State.INSTALLING -> "بنثبّت…"
            UpdateView.State.FAILED -> "جرّب تاني"
        }
        val r = RectF(24f, h - 92 - bot, w - 24, h - 34 - bot)
        val locked = !done && s == UpdateView.State.AVAILABLE && !agreed
        val filled = if (!done && s == UpdateView.State.DOWNLOADING) fraction.coerceIn(0f, 1f) else 1f
        val blue = argb(if (locked) 0xFF2B3A6B else 0xFF2D5BFF); val dim = argb(0x17FFFFFF)
        val bar = LinearGradient(r.right, 0f, r.left, 0f, intArrayOf(blue, blue, dim, dim), floatArrayOf(0f, filled, filled, 1f), Shader.TileMode.CLAMP)
        val busy = !done && (s == UpdateView.State.CHECKING || s == UpdateView.State.DOWNLOADING ||
            s == UpdateView.State.VERIFYING || s == UpdateView.State.INSTALLING)
        button(c, r, label, 15f, 700, argb(if (locked) 0xB3FFFFFF else 0xFFFFFFFF), 0, bar,
            if (busy) null else ({ if (locked) { shakeAt = now() } else { onPrimary() } }))
    }

    private fun terms(c: Canvas) {
        val t = ease(since(sheetAt) / .45f)
        val shown = if (sheet) t else 1 - t
        hits.clear()
        paint.color = argb(0xCC05081A, shown); c.drawRect(0f, 0f, w, h, paint)
        val items = listOf("حسابك شخصي، وما ينفعش تشاركه مع حد.", "الغش في الامتحانات ممكن يلغي النتيجة.",
            "المحاضرات والامتحانات للاستخدام الشخصي، وممنوع تسجيلها أو نشرها.",
            "التزم بالاحترام في الشات، وممكن الحساب يتوقف عند المخالفة.",
            "نزّل التطبيق من المصدر الرسمي لـ BY HIM بس.", "الشروط ممكن تتغير مع التحديثات الجديدة.")
        val rows = items.mapIndexed { i, s -> layout("${i + 1}. $s", w - 44, 13.5f, 400, argb(0xFFD5DCFA), false, 1.55f) }
        val height = 22 + 40 + rows.sumOf { it.height } + 14 + 52 + 18 + bot
        val y = h - height * shown
        box(c, RectF(0f, y, w, h + 32), 32f, argb(0xFF121A47), argb(0x30FFFFFF))
        var py = y + 22
        text(c, "الشروط والأحكام", 22f, py, w - 44, 19f, 700, Color.WHITE, false); py += 40
        rows.forEach { c.save(); c.translate(22f, py); it.draw(c); c.restore(); py += it.height }
        hits.add(RectF(0f, 0f, w, y) to { sheet = false; sheetAt = now() })
        button(c, RectF(22f, py + 14, w - 22, py + 66), "تمام، موافق", 15f, 700, Color.WHITE, argb(0xFF2D5BFF)) {
            agreed = true; sheet = false; sheetAt = now()
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.x / d; val y = e.y / d
        val onNumber = paged && !sheet && y < ty + canvasH && since(openedAt) < if (done) 7f else 3.9f
        val local = PointF((x - w / 2) / zoom + w / 2, (y - ty - canvasH * .58f) / zoom + canvasH * .58f)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { held = true; downX = x; downY = y; lastY = y; if (onNumber) finger = local }
            MotionEvent.ACTION_MOVE -> {
                if (finger != null) finger = local
                else if (paged && !sheet) scrolled = (scrolled + lastY - y).coerceIn(0f, maxScroll)
                lastY = y
            }
            MotionEvent.ACTION_UP -> {
                held = false; finger = null
                if (hypot(x - downX, y - downY) < 12) hits.lastOrNull { it.first.contains(x, y) }?.second?.invoke()
            }
            MotionEvent.ACTION_CANCEL -> { held = false; finger = null }
        }
        return true
    }
}
