package com.byhim.app

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.text.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.*
import kotlin.random.Random

/** Native port of the old update page. All units are dp, same numbers as the CSS. */
open class PageView(context: Context) : View(context) {
    var required = false
        set(v) { field = v; invalidate() }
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
        set(v) { field = v; invalidate() }
    var changelog = ""
        set(v) { if (field != v) { field = v; cachedNotes = null; index = 0; invalidate() } }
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
    private var lastFrame = 0L; private var step = 1f
    private val orbs = TagOrbs()
    private var index = 0; private var slideAt = 0L
    private var orbY = 0f; private var orbSize = 0f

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

    /** Soft elliptical light; paint only, never changes layout. */
    private fun halo(c: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, color: Int) {
        paint.style = Paint.Style.FILL; paint.color = Color.BLACK
        paint.shader = RadialGradient(0f, 0f, 1f, color, color and 0xFFFFFF, Shader.TileMode.CLAMP)
            .apply { setLocalMatrix(Matrix().apply { setScale(rx, ry); postTranslate(cx, cy) }) }
        c.drawRect(cx - rx, cy - ry, cx + rx, cy + ry, paint); paint.shader = null
    }

    private fun button(c: Canvas, r: RectF, label: String, size: Float, weight: Int, color: Int, fill: Int,
                       shader: Shader? = null, action: (() -> Unit)?) {
        c.save()
        if (action != null && held && r.contains(downX, downY)) c.scale(.97f, .97f, r.centerX(), r.centerY())
        if (fill != 0 || shader != null) {
            halo(c, r.centerX(), r.bottom - 4, r.width() * .48f, 26f, argb(0x558B5CFF))
            box(c, r, r.height() / 2, fill, 0, shader)
            box(c, r, r.height() / 2, 0, argb(0x40FFFFFF),
                LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(argb(0x40FFFFFF), 0, argb(0x22000000)), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP))
        }
        val l = layout(label, r.width(), size, weight, color, true, 1f)
        c.translate(r.left, r.centerY() - l.height / 2f); l.draw(c); c.restore()
        if (action != null) hits.add(r to action)
    }

    private fun background(c: Canvas) {
        paint.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(argb(0xFF7C4DFF), argb(0xFF3B1D8F), argb(0xFF140B2E), argb(0xFF08050F)),
            floatArrayOf(0f, .3f, .6f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = RadialGradient(0f, 0f, 1f, argb(0xFFFF5CA8), argb(0x00FF5CA8), Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(w * .9f * .7f, h * .45f * .7f); postTranslate(w * .8f, h * .06f) })
        }
        c.drawRect(0f, 0f, w, h, paint); paint.shader = null
        halo(c, 0f, h * .42f, w * .9f, h * .28f, argb(0x6638C8FF))
        halo(c, w, h * .72f, w * .9f, h * .3f, argb(0x55FF5CA8))
        pattern(c, top0)
    }

    override fun onDraw(c: Canvas) {
        if (born == 0L) born = now()
        @Suppress("DEPRECATION")
        rootWindowInsets?.let { top0 = it.systemWindowInsetTop / d; bot = it.systemWindowInsetBottom / d }
        w = width / d; h = height / d
        val small = h <= 700
        hits.clear()
        val frame = now()
        step = if (lastFrame == 0L) 1f else ((frame - lastFrame) / 16.67f).coerceIn(0f, 2f)
        lastFrame = frame
        c.save(); c.scale(d, d)
        if (done && !paged) { paged = true; openedAt = now() - 900; slideAt = now() }
        val open = if (openedAt == 0L) -1f else since(openedAt)
        if (!paged && open >= .9f) {
            paged = true; onOpened()
            slideAt = now(); orbs.burst(60f)
        }
        if (paged) page(c, small) else ask(c)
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
    private fun animating() = paged || held || since(shakeAt) < .6f || since(sheetAt) < .6f || since(born) < 1.5f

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
        val kind = OrbTag.of(item.tag)
        val name = if (item.tag.isEmpty()) "" else kind.label
        val color = kind.color
        val accent = if (name.isEmpty()) 0xFFC4B0FFL else color
        val inner = width - 40
        val title = layout(item.title, inner, 18f, 700, Color.WHITE, false, 1.2f)
        val body = if (item.text.isEmpty()) null else layout(item.text, inner, 13.5f, 300, argb(0xFFDCD5F2), false, 1.45f)
        val pic = picture(null, item.image, x + 20, 0f, inner)
        val height = 16 + pic + (if (name.isEmpty()) 0 else 36) + title.height + (body?.let { it.height + 6 } ?: 0) + 16
        if (c == null) return height
        val r = RectF(x, y, x + width, y + height)
        box(c, r, 22f, argb(0xCC160E2A))
        box(c, r, 22f, 0, argb(accent, .45f),
            LinearGradient(r.right, r.top, r.left, r.bottom, argb(accent, .30f), argb(accent, .03f), Shader.TileMode.CLAMP))
        box(c, RectF(r.right - 5, r.top + 18, r.right - 1, r.bottom - 18), 2f, argb(accent))
        var py = y + 16
        picture(c, item.image, x + 20, py, inner); py += pic
        if (name.isNotEmpty()) {
            val tw = font(11.5f, 700).measureText(name) + 26
            val chip = RectF(r.right - 20 - tw, py, r.right - 20, py + 26)
            box(c, chip, 13f, argb(color))
            text(c, name, chip.left, py + 4, tw, 11.5f, 700, argb(0xFF140B2E)); py += 36
        }
        c.save(); c.translate(x + 20, py); title.draw(c)
        body?.let { c.translate(0f, title.height + 6f); it.draw(c) }
        c.restore()
        return height
    }

    /** Dot pattern that fades from top to bottom. */
    private fun pattern(c: Canvas, top: Float) {
        paint.style = Paint.Style.FILL; paint.shader = null
        var y = top + 14; var odd = false
        while (y < h * .75f) {
            paint.color = argb(0x55FFFFFF, 1 - y / (h * .75f))
            var x = if (odd) 23f else 12f
            while (x < w) { c.drawCircle(x, y, 1.6f, paint); x += 22 }
            y += 19; odd = !odd
        }
    }

    private fun liquid(c: Canvas, r: RectF) {
        c.save(); c.clipPath(Path().apply { addRoundRect(r, r.height() / 2, r.height() / 2, Path.Direction.CW) })
        paint.color = argb(0xFF3B1D8F); c.drawRect(r, paint)
        val t = now() % 1_000_000 / 1000f
        listOf(0xAAFF5CA8L to 0f, 0xFF7C4DFFL to 2.4f).forEachIndexed { n, (color, phase) ->
            val wave = Path(); wave.moveTo(r.left, r.bottom)
            var x = r.left
            while (x <= r.right + 6) { wave.lineTo(x, r.top + 16 + n * 9 + sin(x / 34 + t * (2.2f - n) + phase) * 7); x += 6 }
            wave.lineTo(r.right, r.bottom); wave.close()
            paint.color = argb(color); c.drawPath(wave, paint)
        }
        c.restore()
    }

    private fun ask(c: Canvas) {
        val t = since(born) - .1f
        if (t < 0) return
        paint.shader = null; paint.style = Paint.Style.FILL; paint.color = argb(0x99000000, t / .4f); c.drawRect(0f, 0f, w, h, paint)
        val n = notes()
        c.save(); c.translate(0f, (1 - ease(t / .6f)) * h)
        val top = top0 + 10
        val sheetBox = RectF(0f, top, w, h + 40)
        box(c, sheetBox, 34f, 0, 0, LinearGradient(0f, top, 0f, h, intArrayOf(argb(0xFF7C4DFF), argb(0xFF3B1D8F), argb(0xFF140B2E), argb(0xFF08050F)),
            floatArrayOf(0f, .28f, .62f, 1f), Shader.TileMode.CLAMP))
        halo(c, w * .85f, top + 60, w * .8f, 220f, argb(0x88FF5CA8))
        pattern(c, top)
        var y = top + 34
        y += text(c, "ما الجديد؟", 24f, y, w - 48, 34f, 700, Color.WHITE, false) + 4
        y += text(c, "الإصدار $toVersion  ·  ${n.title}", 24f, y, w - 48, 14f, 400, argb(0xFFE4DAFF), false) + 16
        val end = h - bot - 142
        c.save(); c.clipRect(0f, y, w, max(y, end))
        var py = y - scrolled
        val start = py
        if (n.intro.isNotEmpty()) py += text(c, n.intro, 24f, py, w - 48, 14f, 300, argb(0xFFD6C8FF), false, 1.6f) + 14
        py += picture(c, n.image, 20f, py, w - 40)
        n.items.forEachIndexed { i, item ->
            val rh = card(c, item, 20f, py, w - 40)
            val seen = RectF(20f, max(py, y), w - 20, min(py + rh, end))
            if (seen.height() > 0) hits.add(seen to { index = i; openedAt = now(); scrolled = 0f })
            py += rh + 12
        }
        c.restore()
        maxScroll = max(0f, py - start - (end - y))
        val r = RectF(24f, h - bot - 130, w - 24, h - bot - 68)
        liquid(c, r)
        button(c, r, "يلا حدّث", 16f, 700, Color.WHITE, 0) {
            if (openedAt == 0L) { index = 0; openedAt = now(); scrolled = 0f }
        }
        if (!required) button(c, RectF(24f, h - bot - 60, w - 24, h - bot - 18), "بعدين", 14f, 400, argb(0xB0FFFFFF), 0) { onSecondary() }
        c.restore()
    }

    private fun go(to: Int) {
        val count = max(1, notes().items.size)
        index = (to + count) % count; slideAt = now(); scrolled = 0f
    }

    private fun page(c: Canvas, small: Boolean) {
        background(c)
        val n = notes()
        val items = n.items.ifEmpty { listOf(Item("", n.title, n.intro, "")) }
        index = index.coerceIn(0, items.size - 1)
        if (!held && !sheet && scrolled == 0f && items.size > 1 && since(slideAt) > 4.5f) go(index + 1)
        val item = items[index]
        val tag = OrbTag.of(item.tag)
        orbs.show(tag)

        text(c, if (done) "اتحدّثت خلاص" else "تحديث BY HIM", 0f, top0 + 62, w, 22f, 700, Color.WHITE)
        text(c, if (done) "من $fromVersion لـ $toVersion" else "الإصدار $toVersion", 0f, top0 + 94, w, 13f, 400, argb(0xFFD6C8FF))

        orbSize = min(w * .7f, h * if (small) .26f else .32f)
        orbY = top0 + 120 + orbSize / 2
        halo(c, w / 2, orbY, orbSize * .7f, orbSize * .6f, argb(tag.color, .28f))
        orbs.draw(c, w / 2, orbY, orbSize, finger, step, if (!done && state == UpdateView.State.DOWNLOADING) fraction.coerceIn(0f, 1f) else 1f)

        // نقط التنقل
        val dotsY = orbY + orbSize / 2 + 10
        var x = w / 2 + (items.size - 1) * 7f + 6
        items.indices.forEach { i ->
            val wide = if (i == index) 9f else 3f
            box(c, RectF(x - wide - 3, dotsY, x, dotsY + 6), 3f, argb(if (i == index) tag.color else 0x55FFFFFFL))
            x -= wide + 9
        }

        val top = dotsY + 18
        val end = h - 146 - bot
        c.save(); c.clipRect(0f, top, w, max(top, end))
        val fade = ease(since(slideAt) / .4f)
        c.saveLayerAlpha(0f, top, w, max(top, end), (fade * 255).toInt())
        var y = top - scrolled + 14 * (1 - fade)
        val start = y
        val tw = font(12f, 700).measureText(tag.label) + 30
        box(c, RectF((w - tw) / 2, y, (w + tw) / 2, y + 28), 14f, argb(tag.color))
        text(c, tag.label, (w - tw) / 2, y + 4, tw, 12f, 700, argb(0xFF140B2E)); y += 38
        y += text(c, item.title, 24f, y, w - 48, if (small) 19f else 23f, 700, Color.WHITE) + 8
        if (item.text.isNotEmpty()) y += text(c, item.text, 32f, y, w - 64, 14f, 300, argb(0xFFDCD5F2), true, 1.55f) + 10
        y += picture(c, item.image.ifEmpty { if (index == 0) n.image else "" }, 24f, y, w - 48)
        c.restore(); c.restore()
        maxScroll = max(0f, y - start - (end - top))

        footer(c)
        val busy = state == UpdateView.State.CHECKING || state == UpdateView.State.VERIFYING || state == UpdateView.State.INSTALLING
        if (done || (!busy && (!required || state == UpdateView.State.DOWNLOADING))) {
            val label = if (done) "تخطي" else if (state == UpdateView.State.DOWNLOADING) "إلغاء" else "لاحقًا"
            val cw = font(13.5f, 700).measureText(label) + 40
            val r = RectF(20f, top0 + 14, 20 + cw, top0 + 50)
            box(c, r, 18f, argb(0x1FFFFFFF), argb(0x40FFFFFF))
            button(c, r, label, 13.5f, 700, Color.WHITE, 0) { onSecondary() }
        }
        if (sheet || since(sheetAt) < .45f) terms(c)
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
        val onOrb = paged && !sheet && abs(y - orbY) < orbSize / 2
        val local = PointF(x, y)
        invalidate()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { held = true; downX = x; downY = y; lastY = y; if (onOrb) finger = local }
            MotionEvent.ACTION_MOVE -> {
                if (finger != null) finger = local
                else if (!sheet) scrolled = (scrolled + lastY - y).coerceIn(0f, maxScroll)
                lastY = y
            }
            MotionEvent.ACTION_UP -> {
                held = false; finger = null
                val dx = x - downX
                if (paged && !sheet && abs(dx) > 50 && abs(dx) > abs(y - downY)) go(index + if (dx > 0) 1 else -1)
                else if (hypot(dx, y - downY) < 12) hits.lastOrNull { it.first.contains(x, y) }?.second?.invoke()
            }
            MotionEvent.ACTION_CANCEL -> { held = false; finger = null }
        }
        return true
    }
}
