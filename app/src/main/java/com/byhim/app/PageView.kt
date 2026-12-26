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
        set(v) { field = v; cachedNotes = null; invalidate() }
    private var cachedNotes: Notes? = null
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
    private var lastFrame = 0L; private var step = 1f; private var damp = .86f; private var restless = false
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
        q.vx = (q.vx + (x - q.x) * k * step) * damp; q.vy = (q.vy + (y - q.y) * k * step) * damp
        finger?.let {
            val dx = q.x - it.x; val dy = q.y - it.y; val r = max(1f, hypot(dx, dy))
            if (r < 60) { val f = (60 - r) / 60 * 4.5f * step; q.vx += dx / r * f; q.vy += dy / r * f }
        }
        q.x += q.vx * step; q.y += q.vy * step
        if (abs(q.vx) > .02f || abs(q.vy) > .02f || abs(x - q.x) > .1f || abs(y - q.y) > .1f) restless = true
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
        tint.shader = LinearGradient(0f, hi, 0f, lo, Color.WHITE, argb(0xFFD9C9FF), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, canvasH, tint)
        c.restore(); c.restore()
    }

    private fun background(c: Canvas) {
        paint.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(argb(0xFF7C4DFF), argb(0xFF3B1D8F), argb(0xFF140B2E), argb(0xFF08050F)),
            floatArrayOf(0f, .3f, .6f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = RadialGradient(0f, 0f, 1f, argb(0xFFFF5CA8), argb(0x00FF5CA8), Shader.TileMode.CLAMP).apply {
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
        val frame = now()
        step = if (lastFrame == 0L) 1f else ((frame - lastFrame) / 16.67f).coerceIn(0f, 2f)
        lastFrame = frame; damp = .86f.pow(step); restless = false
        c.save(); c.scale(d, d)
        if (done && !paged) { paged = true; openedAt = now() - 900 }
        val open = if (openedAt == 0L) -1f else since(openedAt)
        if (!paged && open >= .9f) {
            paged = true; onOpened()
            if (rebuild) build()
            (fixed + moving).forEach { it.x += (Random.nextFloat() - .5f) * 160; it.y += 80 + Random.nextFloat() * 120 }
        }
        if (paged) page(c, open - .9f, small) else ask(c)
        if (!done && open in 0f..1.8f) wipe(c, open)
        if (!done && state == UpdateView.State.INSTALLING) {
            paint.color = Color.BLACK; c.drawRect(0f, 0f, w, h, paint)
            text(c, "أندرويد بيثبّت النسخة…", 0f, h / 2 - 10, w, 14f, 400, argb(0xFF8A8A95))
            hits.clear()
        }
        c.restore()
        if (animating()) postInvalidateOnAnimation() else lastFrame = 0L
    }

    /** False only when the next frame would look exactly like this one. */
    private fun animating(): Boolean {
        if (held || restless || rebuild || since(shakeAt) < .6f || since(sheetAt) < .6f) return true
        if (state == UpdateView.State.DOWNLOADING) return true
        if (!paged) return openedAt != 0L || since(born) < 3.3f || (blur == null && parent != null)
        val revealAfter = if (done) 6.1f else 3f
        return since(openedAt) < .9f + revealAfter + 2.5f + notes().items.size * .13f
    }

    private fun wipe(c: Canvas, t: Float) {
        listOf(0xFF08050FL, 0xFF3B1D8FL, 0xFF7C4DFFL).forEachIndexed { i, color ->
            val rise = ease((t - i * .13f) / .5f)
            val leave = ease((t - .9f - (2 - i) * .09f) / .55f)
            if (rise > 0) { paint.color = argb(color); c.drawRect(0f, h * (1 - rise) - h * 1.01f * leave, w, h - h * 1.01f * leave, paint) }
        }
    }

    private fun lines() = changelog.split('\n', '|').map { it.trim() }.filter { it.isNotEmpty() }

    private class Item(val tag: String, val title: String, val text: String, val image: String)
    private class Notes(val title: String, val intro: String, val image: String, val items: List<Item>)

    private fun notes(): Notes = cachedNotes ?: parseNotes().also { cachedNotes = it }

    private fun parseNotes(): Notes {
        if (changelog.startsWith("{")) runCatching {
            val j = org.json.JSONObject(changelog); val a = j.getJSONArray("items")
            return Notes(j.optString("title", "تحديث جديد"), j.optString("intro"), j.optString("image"), List(a.length()) {
                val o = a.getJSONObject(it)
                Item(o.optString("tag"), o.optString("title"), o.optString("text"), o.optString("image"))
            })
        }
        val l = lines()
        return Notes(l.firstOrNull() ?: "تحديث جديد", "", "", l.drop(1).ifEmpty { listOf("تحسينات وإصلاحات") }.map { Item("", it, "", "") })
    }

    private val images = HashMap<String, Bitmap?>()
    private fun image(url: String): Bitmap? {
        if (!url.startsWith("https://")) return null
        if (url !in images) {
            images[url] = null
            Thread {
                val bmp = runCatching {
                    val link = java.net.URL(url).openConnection().apply { connectTimeout = 12000; readTimeout = 12000 }
                    val bytes = link.getInputStream().use { it.readBytes() }
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                    o.inSampleSize = max(1, o.outWidth / 900); o.inJustDecodeBounds = false
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                }.getOrNull()
                post {
                    images[url] = bmp; invalidate()
                    // فشلت؟ امسحها من الكاش عشان تتجرب تاني
                    if (bmp == null) postDelayed({ images.remove(url); invalidate() }, 8000)
                }
            }.start()
        }
        return images[url]
    }

    /** Draws the picture at its own ratio; returns the height used (0 until loaded). */
    private fun picture(c: Canvas?, url: String, x: Float, y: Float, width: Float): Float {
        val b = image(url) ?: return 0f
        val hh = min(width * b.height / b.width, width * .75f)
        if (c != null) {
            val r = RectF(x, y, x + width, y + hh)
            c.save(); c.clipPath(Path().apply { addRoundRect(r, 18f, 18f, Path.Direction.CW) })
            val cropH = (b.width * hh / width).toInt().coerceAtMost(b.height)
            val from = Rect(0, (b.height - cropH) / 2, b.width, (b.height + cropH) / 2)
            c.drawBitmap(b, from, r, Paint(Paint.FILTER_BITMAP_FLAG)); c.restore()
        }
        return hh + 10
    }

    /** One feature card. Pass c = null to only measure. */
    private fun card(c: Canvas?, item: Item, x: Float, y: Float, width: Float): Float {
        val (name, color) = when (item.tag) {
            "جديد" -> "إضافة جديدة" to 0xFF2EE6A6L
            "شكل" -> "تحديث شكلي" to 0xFFFF5CA8L
            "داخلي" -> "تحديث داخلي" to 0xFF5CC8FFL
            "إصلاح" -> "إصلاح" to 0xFFFFB03AL
            else -> item.tag to 0xFFC4B0FFL
        }
        val inner = width - 32
        val title = layout(item.title, inner, 19f, 700, Color.WHITE, false, 1.2f)
        val body = if (item.text.isEmpty()) null else layout(item.text, inner, 13.5f, 300, argb(0xFFCFC8E8), false, 1.4f)
        val pic = picture(null, item.image, x + 16, 0f, inner)
        val height = 14 + pic + (if (name.isEmpty()) 0 else 32) + title.height + (body?.let { it.height + 6 } ?: 0) + 14
        if (c == null) return height
        val r = RectF(x, y, x + width, y + height)
        box(c, r, 24f, argb(0x14FFFFFF), argb(0x26FFFFFF))
        var py = y + 14
        picture(c, item.image, x + 16, py, inner); py += pic
        if (name.isNotEmpty()) {
            val tw = font(11.5f, 700).measureText(name) + 24
            val chip = RectF(r.right - 16 - tw, py, r.right - 16, py + 24)
            box(c, chip, 12f, argb(color, .18f))
            text(c, name, chip.left, py + 3, tw, 11.5f, 700, argb(color)); py += 32
        }
        c.save(); c.translate(x + 16, py); title.draw(c)
        body?.let { c.translate(0f, title.height + 6f); it.draw(c) }
        c.restore()
        return height
    }

    private var blur: Bitmap? = null

    private fun ask(c: Canvas) {
        val t = since(born) - .1f
        if (t < 0) return
        if (blur == null) (parent as? android.view.ViewGroup)?.getChildAt(0)?.takeIf { it !== this && it.width > 0 }?.let { behind ->
            val bmp = Bitmap.createBitmap(max(1, width / 20), max(1, height / 20), Bitmap.Config.ARGB_8888)
            Canvas(bmp).apply { scale(.05f, .05f); behind.draw(this) }
            blur = bmp
        }
        val all = RectF(0f, 0f, w, h)
        blur?.let { c.drawBitmap(it, null, all, Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (ease(t / .4f) * 255).toInt() }) }
        paint.color = argb(0xC2050308, t / .4f); c.drawRect(all, paint)

        val n = notes()
        val sw = min(460f, w - 20); val x = (w - sw) / 2
        val inner = sw - 44; val left = x + 22
        val titleH = layout(n.title, inner, 25f, 700, Color.WHITE, false, 1.2f).height.toFloat()
        val headH = 28f + 26 + 10 + titleH + 14 + 34 + 16
        val footH = 126f
        var content = picture(null, n.image, 0f, 0f, inner)
        if (n.intro.isNotEmpty()) content += layout(n.intro, inner, 13.5f, 300, 0, false, 1.5f).height + 10
        n.items.forEach { content += row(null, it, 0f, 0f, inner) }
        val view = min(content, max(60f, h - top0 - bot - 40 - headH - footH))
        val height = headH + view + footH
        maxScroll = max(0f, content - view)
        val y = h - bot - 10 - height + (1 - spring(t / .65f)) * (height + bot + 40)

        // اللوح: زجاج غامق + توهج بنفسجي + إطار ضوئي بيلف
        val sheetBox = RectF(x, y, x + sw, y + height)
        box(c, sheetBox, 34f, argb(0xFF0C0A12))
        val glow = RadialGradient(x + sw * .82f, y, sw * .85f, argb(0x667C4DFF), 0, Shader.TileMode.CLAMP)
        box(c, sheetBox, 34f, 0, 0, glow)
        val edge = SweepGradient(sheetBox.centerX(), sheetBox.centerY(),
            intArrayOf(argb(0x22FFFFFF), argb(0xFFB79CFF), argb(0x22FFFFFF), argb(0xAAFF8AC2), argb(0x22FFFFFF)), null)
        edge.setLocalMatrix(Matrix().apply { setRotate(ease(t / 3f) * 300, sheetBox.centerX(), sheetBox.centerY()) })
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.2f; paint.color = Color.WHITE; paint.shader = edge
        c.drawRoundRect(sheetBox, 34f, 34f, paint)
        paint.shader = null; paint.style = Paint.Style.FILL
        paint.color = argb(0x40FFFFFF)
        c.drawRoundRect(x + sw / 2 - 20, y + 11, x + sw / 2 + 20, y + 15, 2f, 2f, paint)

        var py = y + 28
        val label = "تحديث جديد"
        val lw = font(11.5f, 700).measureText(label) + 34
        val chip = RectF(left + inner - lw, py, left + inner, py + 26)
        box(c, chip, 13f, argb(0x1FB79CFF), argb(0x40B79CFF))
        paint.color = argb(0xFF2EE6A6); c.drawCircle(chip.right - 13, chip.centerY(), 3f, paint)
        text(c, label, chip.left, py + 4, lw - 16, 11.5f, 700, argb(0xFFD9CCFF))
        py += 36
        py += text(c, n.title, left, py, inner, 25f, 700, Color.WHITE, false) + 14

        // من الإصدار الحالي للجديد (يمين لشمال)
        var right = left + inner
        fun pill(s: String, fill: Int, color: Int) {
            val pw = font(13f, 700).measureText(s) + 30
            val r = RectF(right - pw, py, right, py + 32)
            box(c, r, 16f, fill)
            text(c, s, r.left, py + 6, pw, 13f, 700, color)
            right = r.left - 8
        }
        if (installed.isNotEmpty() && installed != toVersion) {
            pill(installed, argb(0x14FFFFFF), argb(0xFF8E899C))
            text(c, "←", right - 20, py + 5, 20f, 15f, 400, argb(0xFF8E899C))
            right -= 28
        }
        pill(toVersion, argb(0xFF7C4DFF), Color.WHITE)
        py = y + headH

        c.save(); c.clipRect(x, py, x + sw, py + view)
        var cy = py - scrolled
        cy += picture(c, n.image, left, cy, inner)
        if (n.intro.isNotEmpty()) cy += text(c, n.intro, left, cy, inner, 13.5f, 300, argb(0xFFBDB6CF), false, 1.5f) + 10
        n.items.forEachIndexed { i, item ->
            val rh = row(null, item, left, cy, inner)
            appear(c, t, .2f + i * .08f, RectF(left, cy, left + inner, cy + rh)) { row(c, item, left, cy, inner) }
            cy += rh
        }
        c.restore()

        val by = py + view + 16
        val main = RectF(left, by, left + inner, by + 56)
        button(c, main, "حدّث دلوقتي", 15.5f, 700, argb(0xFF140B2E), Color.WHITE) {
            if (openedAt == 0L) { openedAt = now(); scrolled = 0f }
        }
        // لمعة بتعدي على الزرار مرتين
        val sweep = (t - .8f) / 1.2f
        if (sweep > 0f && sweep < 2f) {
            val sx = main.left - 80 + (main.width() + 160) * (sweep % 1f)
            c.save(); c.clipPath(Path().apply { addRoundRect(main, 28f, 28f, Path.Direction.CW) })
            paint.color = Color.BLACK
            paint.shader = LinearGradient(sx - 50, 0f, sx + 50, 0f, intArrayOf(0, argb(0x557C4DFF), 0), null, Shader.TileMode.CLAMP)
            c.drawRect(main, paint); paint.shader = null; c.restore()
        }
        button(c, RectF(left, by + 62, left + inner, by + 102), "بعدين", 13.5f, 400, argb(0x99FFFFFF), 0) { onSecondary() }
    }

    private val installed by lazy {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }

    /** One line of the message list. Pass c = null to only measure. */
    private fun row(c: Canvas?, item: Item, x: Float, y: Float, width: Float): Float {
        val color = when (item.tag) {
            "جديد" -> 0xFF2EE6A6L
            "شكل" -> 0xFFFF5CA8L
            "داخلي" -> 0xFF5CC8FFL
            "إصلاح" -> 0xFFFFB03AL
            else -> 0xFFC4B0FFL
        }
        val inner = width - 26
        val tag = if (item.tag.isEmpty()) null else layout(item.tag, inner, 11f, 700, argb(color), false, 1.1f)
        val title = layout(item.title, inner, 15f, 600, Color.WHITE, false, 1.25f)
        val body = if (item.text.isEmpty()) null else layout(item.text, inner, 12.5f, 300, argb(0xFF9F9AAE), false, 1.4f)
        val pic = picture(null, item.image, x, 0f, width)
        val words = (tag?.let { it.height + 2 } ?: 0) + title.height + (body?.let { it.height + 4 } ?: 0)
        val height = 13 + words + (if (pic > 0) pic + 8 else 0f) + 13
        if (c == null) return height
        paint.color = argb(0x14FFFFFF); c.drawRect(x, y, x + width, y + 1, paint)
        val dotY = y + 13 + (tag?.height ?: title.getLineBottom(0)) / 2f
        paint.color = argb(color, .18f); c.drawCircle(x + width - 6, dotY, 8f, paint)
        paint.color = argb(color); c.drawCircle(x + width - 6, dotY, 3f, paint)
        c.save(); c.translate(x, y + 13)
        tag?.let { it.draw(c); c.translate(0f, it.height + 2f) }
        title.draw(c)
        body?.let { c.translate(0f, title.height + 4f); it.draw(c) }
        c.restore()
        if (pic > 0) picture(c, item.image, x, y + 21 + words, width)
        return height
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
            if (done) text(c, "بنجهّزلك الجديد…", 0f, h * .78f - 20, w, 15f, 400, argb(0xFFD6C8FF))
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
        var y = top0 + h * if (small) .27f else .30f
        val end = h - 146 - bot
        val tagText = "الإصدار $toVersion"
        val tw = font(12.5f, 400).measureText(tagText) + 34
        val tagBox = RectF((w - tw) / 2, y, (w + tw) / 2, y + 32)
        appear(c, u, .55f, tagBox) {
            box(c, tagBox, 16f, argb(0x2E7C4DFF), argb(0x40C4B0FF))
            text(c, tagText, tagBox.left, y + 6, tw, 12.5f, 400, argb(0xFFD6C8FF))
        }
        y += 32 + if (small) 6 else 10
        val n = notes()
        val size = if (small) 20f else 25f
        val hh = layout(n.title, w - 40, size, 700, 0, true, 1.2f).height.toFloat()
        appear(c, u, .68f, RectF(20f, y, w - 20, y + hh)) { text(c, n.title, 20f, y, w - 40, size, 700, Color.WHITE) }
        y += hh + 12
        val top = y
        c.save(); c.clipRect(0f, top, w, max(top, end))
        y -= scrolled
        val start = y
        if (n.intro.isNotEmpty()) y += text(c, n.intro, 24f, y, w - 48, 14.5f, 300, argb(0xFFD6C8FF), true, 1.6f) + 14
        y += picture(c, n.image, 20f, y, w - 40)
        n.items.forEachIndexed { i, item ->
            val rh = card(null, item, 20f, y, w - 40)
            appear(c, u, .85f + i * .13f, RectF(20f, y, w - 20, y + rh)) { card(c, item, 20f, y, w - 40) }
            y += rh + 12
        }
        c.restore()
        maxScroll = max(0f, y - start - (end - top))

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
            box(c, check, 7f, if (agreed) argb(0xFF7C4DFF) else 0, argb(if (agreed) 0xFF7C4DFF else 0xFFC4B0FF))
            if (agreed) text(c, "✓", check.left, check.top + 2, 22f, 13f, 700, Color.WHITE)
            x -= 31
            text(c, "أوافق على", x - w1, y + 4, w1 + 2, 13f, 400, argb(0xFFC3CCEE))
            hits.add(RectF(x - w1, y - 6, check.right + 6, y + 36) to { agreed = !agreed })
            x -= w1 + 9
            font(13f, 700).apply { color = argb(0xFFC4B0FF); isUnderlineText = true; c.drawText("الشروط والأحكام", x - w2, y + 20, this) }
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
        val blue = argb(if (locked) 0xFF3D2F6B else 0xFF7C4DFF); val dim = argb(0x17FFFFFF)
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
        paint.color = argb(0xCC08050F, shown); c.drawRect(0f, 0f, w, h, paint)
        val items = listOf("حسابك شخصي، وما ينفعش تشاركه مع حد.", "الغش في الامتحانات ممكن يلغي النتيجة.",
            "المحاضرات والامتحانات للاستخدام الشخصي، وممنوع تسجيلها أو نشرها.",
            "التزم بالاحترام في الشات، وممكن الحساب يتوقف عند المخالفة.",
            "نزّل التطبيق من المصدر الرسمي لـ BY HIM بس.", "الشروط ممكن تتغير مع التحديثات الجديدة.")
        val rows = items.mapIndexed { i, s -> layout("${i + 1}. $s", w - 44, 13.5f, 400, argb(0xFFD5DCFA), false, 1.55f) }
        val height = 22 + 40 + rows.sumOf { it.height } + 14 + 52 + 18 + bot
        val y = h - height * shown
        box(c, RectF(0f, y, w, h + 32), 32f, argb(0xFF1C1232), argb(0x30FFFFFF))
        var py = y + 22
        text(c, "الشروط والأحكام", 22f, py, w - 44, 19f, 700, Color.WHITE, false); py += 40
        rows.forEach { c.save(); c.translate(22f, py); it.draw(c); c.restore(); py += it.height }
        hits.add(RectF(0f, 0f, w, y) to { sheet = false; sheetAt = now() })
        button(c, RectF(22f, py + 14, w - 22, py + 66), "تمام، موافق", 15f, 700, Color.WHITE, argb(0xFF7C4DFF)) {
            agreed = true; sheet = false; sheetAt = now()
        }
    }

    /** Back button: closes the terms sheet first. */
    fun closeSheet(): Boolean {
        if (!sheet) return false
        sheet = false; sheetAt = now(); invalidate()
        return true
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.x / d; val y = e.y / d
        val onNumber = paged && !sheet && y < ty + canvasH && since(openedAt) < if (done) 7f else 3.9f
        val local = PointF((x - w / 2) / zoom + w / 2, (y - ty - canvasH * .58f) / zoom + canvasH * .58f)
        invalidate()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { held = true; downX = x; downY = y; lastY = y; if (onNumber) finger = local }
            MotionEvent.ACTION_MOVE -> {
                if (finger != null) finger = local
                else if (!sheet) scrolled = (scrolled + lastY - y).coerceIn(0f, maxScroll)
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
