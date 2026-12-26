package com.byhim.app

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import kotlin.math.*
import kotlin.random.Random

private class Page(val a: String, val b: String, val desc: String, val color: Int, val tint: Int, val g: List<Int>)
private fun hex(s: String) = s.split(' ').map { Color.parseColor("#$it") }

private val pages = listOf(
    Page("كل مذاكرتك", "في مكانها", "محاضراتك وامتحاناتك ومتابعة مستواك كلها قدامك، من غير ما تدوّر بين الجروبات واللينكات.",
        0xFF00B4CC.toInt(), 0xFFC2F6FF.toInt(), hex("d8fbff 22d3ee 0e7490 38bdd0 0e7c96 083344")),
    Page("اعرف", "غلطك فين", "حل الامتحان وشوف نتيجتك على طول، وراجع كل سؤال وقعت فيه قبل ما يتكرر.",
        0xFFFF3D7F.toInt(), 0xFFFFD0E0.toInt(), hex("ffd1e3 ff8a5c c81e63 ff5c93 c2255c 5b0a2e")),
    Page("واقف في حتة؟", "اسأل JIN", "ابعتله سؤالك في أي وقت، وهو يشرحهولك خطوة خطوة لحد ما يثبت معاك.",
        0xFFE8920C.toInt(), 0xFFFFF0C2.toInt(), hex("fff3c4 ffc93c d9870a f0a821 b86e08 4a2a04")),
    Page("تابع", "مستواك", "كل مادة قدامك بنسبة تقدمها، فتعرف أنت فين وتبدأ منين وتكمّل إيه.",
        0xFF6C63FF.toInt(), 0xFFD6D3FF.toInt(), hex("f5d0ff 8b83ff 4338ca 7c74ff 4f46e5 1e1b4b")))

private class Dot(val color: Int, val size: Int, val phase: Float) {
    var x = 0f; var y = 0f; var vx = 0f; var vy = 0f
}

/** كل الرسم بوحدة dp. التقيل (الخلفيات والأشكال والنص) بيتجهز مرة واحدة. */
class IntroView(context: Context) : View(context) {
    private val d = resources.displayMetrics.density
    private val face = resources.getFont(R.font.readex)
    private fun textPaint(weight: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face; fontVariationSettings = "'wght' $weight"
    }
    private val regular = textPaint(400); private val semi = textPaint(600); private val bold = textPaint(700)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val image = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val point = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    private val dots = List(1800) { Dot(if (it % 3 == 0) 1 else 0, it % 4, Random.nextFloat() * 6.3f) }
    // مجموعات ثابتة (لون × حجم × لمعة) علشان النقط تترسم بنداءات قليلة
    private val groups = dots.indices.groupBy { dots[it].color * 100 + dots[it].size * 10 + it % 5 }.values.map { it.toIntArray() }
    private val buffer = FloatArray(dots.size * 2)
    private var shapes = emptyList<List<PointF>>()
    private var backs = emptyList<Bitmap>()
    private var layouts = emptyList<Pair<TextPaint, StaticLayout>>()
    private var w = 0f; private var h = 0f; private var bottom = 0f
    private val screen = RectF()

    private var i = 0; private var old = 0; private var done = false
    private var born = 0L; private var changed = 0L; private var last = 0L
    private var progress = 0f
    private val open = FloatArray(4).also { it[0] = 1f }
    private var downX = 0f; private var downY = 0f; private var downAt = 0L
    private var held = false
    private var touched = 0L
    private var prev = 0
    private var lineEnd = 0f
    private var finger: PointF? = null
    private var ripX = 0f; private var ripY = 0f; private var ripAt = 0L

    private fun ease(t: Float) = 1 - (1 - t.coerceIn(0f, 1f)).pow(4)
    private fun smooth(t: Float) = t.coerceIn(0f, 1f).let { it * it * it * (it * (it * 6 - 15) + 10) }
    private fun alpha(c: Int, a: Float) = (c and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)
    private fun mix(c: Int, a: Float) = Color.rgb(
        (Color.red(c) * a + 255 * (1 - a)).toInt(), (Color.green(c) * a + 255 * (1 - a)).toInt(),
        (Color.blue(c) * a + 255 * (1 - a)).toInt())
    private val now get() = SystemClock.uptimeMillis()
    private val current get() = if (done) 4 else i

    override fun onSizeChanged(nw: Int, nh: Int, ow: Int, oh: Int) {
        w = nw / d; h = nh / d; screen.set(0f, 0f, w, h)
        shapes = (0..4).map { shape(it) }
        backs = pages.mapIndexed { n, page -> back(page, n) }
        layouts = (0..4).map { n ->
            val color = pages[min(n, 3)].color
            val body = if (n == 4) "بنجهّزلك الباقي، استنّانا قريب." else pages[n].desc
            val tp = textPaint(400).apply {
                textSize = 13.5f
                shader = LinearGradient(w - 42, 0f, 24f, 0f, Color.WHITE, mix(color, .6f), Shader.TileMode.CLAMP)
            }
            tp to StaticLayout.Builder.obtain(body, 0, body.length, tp, (w - 66).toInt())
                .setTextDirection(TextDirectionHeuristics.RTL).setLineSpacing(0f, 1.3f).build()
        }
    }

    private fun shape(n: Int): List<PointF> {
        val bw = w.toInt(); val bh = (h * .6f).toInt()
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val k = min(bw * .74f, bh * .62f) / 100
        c.translate(bw / 2f, bh * .5f); c.scale(k, k)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val line = Paint(fill).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        val clear = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        fun path(vararg p: Float) = Path().apply { moveTo(p[0], p[1]); for (j in 2 until p.size step 2) lineTo(p[j], p[j + 1]) }
        fun stroke(width: Float, vararg p: Float) { line.strokeWidth = width; c.drawPath(path(*p), line) }
        fun poly(vararg p: Float) = c.drawPath(path(*p).apply { close() }, fill)
        fun cut(on: Boolean) { fill.xfermode = if (on) clear else null; line.xfermode = fill.xfermode }
        fun spark(x: Float, y: Float, r: Float) = c.drawPath(Path().apply {
            moveTo(x, y - r); quadTo(x, y, x + r, y); quadTo(x, y, x, y + r)
            quadTo(x, y, x - r, y); quadTo(x, y, x, y - r)
        }, fill)
        when (n) {
            0 -> { // كاب التخرج
                c.drawPath(Path().apply { moveTo(-30f, 0f); lineTo(0f, 13f); lineTo(30f, 0f); lineTo(30f, 24f); quadTo(0f, 46f, -30f, 24f); close() }, fill)
                cut(true); stroke(7f, -52f, -12f, 0f, 11f, 52f, -12f); cut(false)
                poly(0f, -36f, 52f, -13f, 0f, 10f, -52f, -13f)
                stroke(4.5f, 43f, -13f, 43f, 20f); poly(39f, 18f, 47f, 18f, 50f, 36f, 36f, 36f)
            }
            1 -> { // هدف وسهم
                line.strokeWidth = 9f; c.drawCircle(-4f, 4f, 41f, line); c.drawCircle(-4f, 4f, 23f, line)
                c.drawCircle(-4f, 4f, 8f, fill)
                cut(true); stroke(18f, -4f, 4f, 46f, -46f); cut(false)
                stroke(6f, -4f, 4f, 42f, -42f); poly(-6f, 6f, 0f, -12f, 12f, 0f)
                stroke(5f, 35f, -49f, 34f, -34f, 49f, -35f); stroke(5f, 43f, -55f, 42f, -42f, 55f, -43f)
            }
            2 -> { // JIN ولمعات
                val t = Paint(fill).apply { typeface = face; textAlign = Paint.Align.CENTER }
                t.textSize = 54f; t.fontVariationSettings = "'wght' 700"; c.drawText("JIN", 0f, 21f, t)
                spark(36f, -38f, 17f); spark(19f, -49f, 7f); spark(-37f, 38f, 11f)
            }
            4 -> { // ترس: تحت البناء
                line.strokeWidth = 15f; c.drawCircle(0f, 0f, 24f, line)
                for (j in 0 until 8) {
                    val a = j * PI.toFloat() / 4
                    stroke(13f, cos(a) * 31, sin(a) * 31, cos(a) * 42, sin(a) * 42)
                }
            }
            else -> { // كاس ونجمة
                c.drawPath(Path().apply { moveTo(-27f, -42f); lineTo(27f, -42f); lineTo(25f, -20f); quadTo(21f, 8f, 0f, 12f); quadTo(-21f, 8f, -25f, -20f); close() }, fill)
                line.strokeWidth = 6.5f
                for (q in listOf(1f, -1f)) c.drawPath(Path().apply { moveTo(q * 26, -35f); cubicTo(q * 52, -38f, q * 46, -4f, q * 19, 0f) }, line)
                c.drawRect(-6f, 9f, 6f, 29f, fill); poly(-17f, 28f, 17f, 28f, 23f, 44f, -23f, 44f)
                cut(true)
                c.drawPath(Path().apply {
                    for (j in 0 until 10) {
                        val a = j * PI.toFloat() / 5 - PI.toFloat() / 2; val r = if (j % 2 == 1) 6f else 14f
                        if (j == 0) moveTo(cos(a) * r, -20 + sin(a) * r) else lineTo(cos(a) * r, -20 + sin(a) * r)
                    }
                    close()
                }, fill)
                cut(false)
            }
        }
        val px = IntArray(bw * bh)
        bmp.getPixels(px, 0, bw, 0, 0, bw, bh); bmp.recycle()
        val pts = ArrayList<PointF>()
        for (y in 0 until bh step 3) for (x in 0 until bw step 3)
            if (px[y * bw + x] ushr 24 > 128) pts.add(PointF(x.toFloat(), y.toFloat()))
        pts.shuffle()
        return pts
    }

    private fun back(page: Page, n: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w.toInt() * 2, h.toInt() * 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); val g = page.g
        c.scale(2f, 2f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        fun fill(s: Shader) { p.shader = s; c.drawRect(0f, 0f, w, h, p) }
        fun oval(x: Float, y: Float, rx: Float, ry: Float, color: Int, stop: Float) =
            fill(RadialGradient(0f, 0f, 1f, intArrayOf(color, color, alpha(color, 0f)), floatArrayOf(0f, stop, 1f), Shader.TileMode.CLAMP)
                .apply { setLocalMatrix(Matrix().apply { setScale(w * rx, h * ry); postTranslate(w * x, h * y) }) })
        fill(LinearGradient(0f, 0f, 0f, h, intArrayOf(g[3], g[4], g[5], Color.BLACK), floatArrayOf(0f, .25f, .5f, .74f), Shader.TileMode.CLAMP))
        oval(.5f, .26f, .9f, .27f, g[2], .3f)
        oval(.05f, .03f, .75f, .30f, g[1], 0f)
        oval(.95f, .10f, .70f, .28f, g[0], 0f)
        decorate(c, n)
        fill(LinearGradient(0f, 0f, 0f, h, intArrayOf(0, 0x80000000.toInt(), Color.BLACK), floatArrayOf(.45f, .62f, .8f), Shader.TileMode.CLAMP))
        fill(RadialGradient(w / 2, h * .3f, w * .6f, 0x33000000, 0, Shader.TileMode.CLAMP))
        return bmp
    }

    /** زينة كل صفحة، بتترسم مرة واحدة جوه الخلفية. */
    private fun decorate(c: Canvas, n: Int) {
        val random = Random(n + 7)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f; color = Color.WHITE }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        fun spark(x: Float, y: Float, r: Float) = c.drawPath(Path().apply {
            moveTo(x, y - r); quadTo(x, y, x + r, y); quadTo(x, y, x, y + r)
            quadTo(x, y, x - r, y); quadTo(x, y, x, y - r)
        }, fill)
        when (n) {
            0 -> for (k in 0 until 9) { // موج
                line.alpha = 70 - k * 6
                val y = h * (.36f + k * .028f)
                c.drawPath(Path().apply {
                    moveTo(-20f, y)
                    cubicTo(w * .25f, y - 60 + k * 5, w * .65f, y + 70 - k * 6, w + 20, y - 25)
                }, line)
            }
            1 -> for (k in 1..6) { // حلقات حوالين الهدف
                line.alpha = 80 - k * 11
                c.drawCircle(w / 2, h * .3f, w * (.2f + k * .13f), line)
                val a = k * 1.9f
                fill.alpha = 170
                c.drawCircle(w / 2 + cos(a) * w * (.2f + k * .13f), h * .3f + sin(a) * w * (.2f + k * .13f), 3f, fill)
            }
            2 -> { // نجوم متوصلة
                val nodes = List(18) { PointF(random.nextFloat() * w, random.nextFloat() * h * .5f) }
                line.alpha = 45
                for (a in nodes) for (b in nodes)
                    if (a.x < b.x && hypot(a.x - b.x, a.y - b.y) < w * .3f) c.drawLine(a.x, a.y, b.x, b.y, line)
                fill.alpha = 190
                nodes.forEachIndexed { k, p -> if (k % 4 == 0) spark(p.x, p.y, 9f) else c.drawCircle(p.x, p.y, 2f, fill) }
            }
            else -> for (k in 0 until 7) { // أشعة نور من فوق
                fill.shader = LinearGradient(0f, 0f, 0f, h * .58f, 0x30FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
                val x = w * (k / 6f * 1.5f - .25f)
                c.drawPath(Path().apply {
                    moveTo(w * .5f, -h * .12f); lineTo(x, h * .6f); lineTo(x + w * .09f, h * .6f); close()
                }, fill)
                fill.shader = null
            }
        }
        // نجوم صغيرة ودواير نور في كل الصفحات
        fill.shader = null
        repeat(70) {
            fill.alpha = 40 + random.nextInt(130)
            c.drawCircle(random.nextFloat() * w, random.nextFloat() * h * .55f, .5f + random.nextFloat(), fill)
        }
        repeat(5) {
            val x = random.nextFloat() * w; val y = random.nextFloat() * h * .5f; val r = 14 + random.nextFloat() * 26
            fill.alpha = 16; c.drawCircle(x, y, r, fill)
            line.alpha = 30; c.drawCircle(x, y, r, line)
        }
    }

    private fun scatter(force: Float) = dots.forEach {
        it.vx += (Random.nextFloat() - .5f) * force; it.vy += (Random.nextFloat() - .5f) * force
    }

    private fun go(n: Int) {
        val next = n.coerceIn(0, pages.size - 1)
        if (next == i) return
        prev = current; old = i; i = next; progress = 0f; changed = now; scatter(12f); invalidate()
    }

    private fun setDone(value: Boolean) { prev = current; old = i; done = value; progress = 0f; changed = now; scatter(12f); invalidate() }

    /** زر الرجوع في الموبايل. */
    fun back(): Boolean {
        if (done) setDone(false) else if (i > 0) go(i - 1) else return false
        return true
    }

    override fun onDraw(c: Canvas) {
        val time = now
        if (born == 0L) {
            born = time; last = time
            // النقط بتبدأ من حوالين نص الشكل وتتجمع
            dots.forEach { it.x = w / 2 + (Random.nextFloat() - .5f) * w; it.y = h * .3f + (Random.nextFloat() - .5f) * h * .4f }
        }
        val step = (time - last).coerceIn(0, 40) / 16.67f
        last = time
        val age = (time - born) / 1000f
        val page = pages[i]
        bottom = (rootWindowInsets?.systemWindowInsetBottom ?: 0) / d
        c.drawColor(Color.BLACK)
        c.save(); c.scale(d, d)

        val skipY = h - bottom - 34
        val barY = skipY - 62
        val descTop = barY - 100
        val titleY = descTop - 16
        val brandY = titleY - 42
        val right = w - 42

        // الخلفية: تنور بعد ما الاسم يقرب يوصل
        val light = smooth((age - 1.25f) / 1.3f)
        val cross = smooth((time - changed) / 600f)
        if (cross < 1 && old != i) { image.alpha = (light * 255).toInt(); c.drawBitmap(backs[old], null, screen, image) }
        image.alpha = (light * (if (old != i) cross else 1f) * 255).toInt()
        c.drawBitmap(backs[i], null, screen, image)

        drawDots(c, time, step, smooth((age - 1.35f) / .6f))

        val since = if (changed == 0L) age - 1.55f else (time - changed) / 1000f
        val size = (w * .074f).coerceIn(22f, 28f)
        fun bar(top: Float, end: Float, a: Float) {
            if (end - top < 1f || a <= 0f) return
            paint.shader = null; paint.color = alpha(page.color, a * .25f)
            c.drawRoundRect(w - 29.5f, top, w - 21.5f, end, 4f, 4f, paint)
            paint.color = Color.BLACK
            paint.shader = LinearGradient(0f, top, 0f, end, intArrayOf(alpha(page.color, a * .4f), alpha(Color.WHITE, a), alpha(page.color, a * .4f)), null, Shader.TileMode.CLAMP)
            c.drawRoundRect(w - 27, top, w - 24, end, 1.5f, 1.5f, paint)
            paint.shader = null
        }

        // BY HIM: يبدأ في النص وبعدين يروح على محاذاة العنوان
        semi.textSize = 40f; semi.shader = null; semi.textAlign = Paint.Align.LEFT
        val word = "BY HIM"
        val gap = 40 * .24f
        val widths = FloatArray(word.length) { semi.measureText(word, it, it + 1) + gap }
        val total = widths.sum() - gap
        val move = smooth((age - .85f) / .8f)
        val small = .35f
        val scale = 1 + (small - 1) * move
        val from = w / 2 - total * scale / 2
        c.save()
        c.translate(from + (right - total * scale - from) * move, h / 2 + 14 + (brandY - h / 2 - 14) * move)
        c.scale(scale, scale)
        var cursor = 0f
        for (k in word.indices) {
            val t = ease((age - .05f - k * .05f) / .6f)
            // مع كل تنقل: الحرف يطلع لفوق ويرجع من تحت، واحد ورا التاني
            val r = if (changed == 0L) 1f else smooth((since - k * .045f) / .5f)
            val roll = if (r < .5f) -r * 2 else (1 - r) * 2
            val side = if (current >= prev) 1f else -1f
            semi.color = alpha(Color.WHITE, t * abs(r - .5f) * 2)
            c.drawText(word, k, k + 1, cursor, (1 - t) * 18 + roll * side * 30, semi)
            cursor += widths[k]
        }
        c.restore()
        // الخط الصغير: يتمسح وبعدين يترسم من تاني
        val erase = if (changed == 0L) 0f else smooth(since / .25f)
        if (changed != 0L && since < .3f) bar(brandY - 11 + 12 * erase, brandY + 1, move)
        else {
            val draw = if (changed == 0L) 1f else smooth((since - .3f) / .4f)
            bar(brandY - 11, brandY - 11 + 12 * draw, move)
        }

        // الخط الجانبي: من أول العنوان لآخر سطر في الوصف
        val desc = layouts[current].second
        val target = descTop + desc.getLineBaseline(desc.lineCount - 1) + 4
        lineEnd = if (lineEnd == 0f) target else lineEnd + (target - lineEnd) * (1 - .8f.pow(step))
        val line = ease((age - 1.55f) / .6f)
        val lineTop = titleY - size * .9f
        bar(lineTop, lineTop + (lineEnd - lineTop) * line, line)

        // النص القديم يخرج، وبعده الجديد يدخل كلمة كلمة
        val dir = if (current >= prev) 1f else -1f
        if (changed != 0L && since < .4f) {
            title(c, prev, titleY, right, size, since, -dir, true)
            body(c, prev, descTop, since, -dir, true)
        }
        val entry = since - if (changed == 0L) .08f else .2f
        title(c, current, titleY, right, size, entry, dir, false)
        body(c, current, descTop, entry - .14f, dir, false)

        if (!done) controls(c, time, age, step, barY, skipY)
        c.restore()
        if (!done && !held && age > 2.4f) {
            progress = min(1f, progress + step / 360f)
            if (progress >= 1 && i < pages.size - 1) go(i + 1)
        }
        // نوقف الرسم لما الشاشة تسكن علشان البطارية، وأي لمسة تشغّله تاني
        if (held || (!done && progress < 1f) || time - maxOf(changed, touched) < 4000) postInvalidateOnAnimation()
    }

    private fun title(c: Canvas, n: Int, y: Float, right: Float, size: Float, since: Float, dir: Float, leaving: Boolean) {
        val color = pages[min(n, 3)].color
        val soft = mix(color, .18f)
        var x = right
        var k = 0
        fun part(text: String, p: TextPaint, start: Int, end: Int) {
            p.textSize = size; p.textAlign = Paint.Align.RIGHT
            p.shader = LinearGradient(x, 0f, x - p.measureText(text), 0f, start, end, Shader.TileMode.CLAMP)
            for (piece in text.split(' ')) {
                val t = if (leaving) smooth((since - k * .025f) / .22f) else ease((since - k * .07f) / .55f)
                val shift = if (leaving) t else 1 - t
                p.alpha = ((if (leaving) 1 - t else t) * 255).toInt()
                c.drawText(piece, x, y + dir * shift * size * 1.1f, p)
                x -= p.measureText(piece) + p.measureText(" ")
                k++
            }
        }
        c.save(); c.clipRect(0f, y - size * 1.25f, w, y + size * .65f)
        part(if (n == 4) "لسه التطبيق" else pages[n].a, regular, Color.WHITE, soft)
        part(if (n == 4) "في البناء" else pages[n].b, bold, soft, mix(color, .75f))
        c.restore()
    }

    private fun body(c: Canvas, n: Int, top: Float, since: Float, dir: Float, leaving: Boolean) {
        val (tp, layout) = layouts[n]
        for (k in 0 until layout.lineCount) {
            val t = if (leaving) smooth(since / .2f) else ease((since - k * .09f) / .55f)
            val shift = if (leaving) t else 1 - t
            tp.alpha = ((if (leaving) 1 - t else t) * 225).toInt()
            c.save(); c.translate(24f, top + dir * shift * 14)
            c.clipRect(0f, layout.getLineTop(k).toFloat(), w - 66, layout.getLineBottom(k).toFloat())
            layout.draw(c); c.restore()
        }
    }

    private fun chip(c: Canvas, label: String, left: Float, y: Float, a: Float) {
        paint.shader = null; paint.color = alpha(Color.WHITE, .08f * a)
        c.drawRoundRect(left, y - 17, left + 72, y + 17, 17f, 17f, paint)
        semi.textSize = 13.5f; semi.shader = null; semi.textAlign = Paint.Align.CENTER
        semi.color = alpha(Color.WHITE, .7f * a)
        c.drawText(label, left + 36, y + 5, semi)
    }

    private fun drawDots(c: Canvas, time: Long, step: Float, shown: Float) {
        val targets = shapes[current]
        if (shown <= 0f || targets.isEmpty()) return
        val clock = time % 1_000_000
        val damp = .85f.pow(step)
        dots.forEachIndexed { k, p ->
            val q = targets[k % targets.size]
            p.vx += (q.x + sin(clock / 700f + p.phase) * 1.3f - p.x) * .014f * step
            p.vy += (q.y + cos(clock / 800f + p.phase) * 1.3f - p.y) * .014f * step
            finger?.let {
                val dx = p.x - it.x; val dy = p.y - it.y; val s = dx * dx + dy * dy
                if (s < 4900) { val f = (4900 - s) / 4900 * 3 * step / max(sqrt(s), 1f); p.vx += dx * f; p.vy += dy * f }
            }
            p.vx *= damp; p.vy *= damp; p.x += p.vx * step; p.y += p.vy * step
        }
        for (group in groups) {
            var n = 0
            for (k in group) { buffer[n++] = dots[k].x; buffer[n++] = dots[k].y }
            val first = dots[group[0]]
            point.strokeWidth = 1.4f + first.size * .65f
            point.color = alpha(if (first.color == 1) pages[i].tint else Color.WHITE,
                shown * (.72f + .28f * sin(clock / 500f + (group[0] % 5) * 1.25f)))
            c.drawPoints(buffer, 0, n, point)
        }
    }

    private fun controls(c: Canvas, time: Long, age: Float, step: Float, barY: Float, skipY: Float) {
        val enter = ease((age - 1.9f) / .7f)
        val color = pages[i].color
        val blend = 1 - .8f.pow(step)
        for (k in open.indices) open[k] += ((if (k == i) 1f else 0f) - open[k]) * blend
        val pill = w - 48 - 3 * 17f
        val y = barY + (1 - enter) * 24
        val press = if (held && downY > barY - 36 && downY < barY + 36) .975f else 1f
        c.save(); c.scale(press, press, w / 2, y)
        var edge = w - 24
        for (k in pages.indices) {
            val o = open[k].coerceIn(0f, 1f)
            val pw = 7 + (pill - 7) * o; val ph = 7 + 45 * o
            val r = RectF(edge - pw, y - ph / 2, edge, y + ph / 2)
            paint.shader = null
            paint.color = alpha(Color.WHITE, enter * (if (k == i) .08f else .25f))
            c.drawRoundRect(r, ph / 2, ph / 2, paint)
            if (k == i) {
                c.save(); c.clipRect(r.right - r.width() * progress, r.top, r.right, r.bottom)
                paint.color = alpha(color, .85f * enter); c.drawRoundRect(r, ph / 2, ph / 2, paint); c.restore()
                semi.textSize = 14f; semi.shader = null; semi.textAlign = Paint.Align.CENTER
                semi.color = alpha(Color.WHITE, enter * ((o - .5f) * 2))
                if (i == pages.size - 1) c.drawText("يلا نبدأ", r.centerX(), y + 5, semi)
                else {
                    val tx = r.centerX() + 10
                    c.drawText("التالي", tx, y + 5, semi)
                    val ax = tx - semi.measureText("التالي") / 2 - 20
                    paint.color = semi.color; paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1.8f; paint.strokeCap = Paint.Cap.ROUND
                    c.drawLine(ax, y, ax + 12, y, paint)
                    c.drawLine(ax, y, ax + 5, y - 5, paint)
                    c.drawLine(ax, y, ax + 5, y + 5, paint)
                    paint.style = Paint.Style.FILL
                }
                ripple(c, r, time)
            }
            edge -= pw + 10
        }
        c.restore()
        val late = ease((age - 2.05f) / .7f)
        val cy = skipY + (1 - late) * 24
        if (i < pages.size - 1) chip(c, "تخطي", 24f, cy, late)
        if (i > 0) chip(c, "رجوع", w - 96, cy, late)
    }

    private fun ripple(c: Canvas, r: RectF, now: Long) {
        val t = (now - ripAt) / 600f
        if (t >= 1f) return
        c.save(); c.clipPath(Path().apply { addRoundRect(r, r.height() / 2, r.height() / 2, Path.Direction.CW) })
        paint.color = alpha(Color.WHITE, .2f * (1 - t))
        c.drawCircle(ripX, ripY, 10 + 170 * ease(t), paint)
        c.restore()
    }

    private fun buzz() {
        val v = context.getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
        v.vibrate(android.os.VibrationEffect.createOneShot(12, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (born == 0L || now - born < 1700) return true
        touched = now; invalidate()
        val x = e.x / d; val y = e.y / d
        val controls = h - (rootWindowInsets?.systemWindowInsetBottom ?: 0) / d - 134
        when (e.action) {
            MotionEvent.ACTION_DOWN -> { ripX = x; ripY = y; if (y > controls && y < controls + 66) ripAt = SystemClock.uptimeMillis(); downX = x; downY = y; downAt = e.eventTime; held = true; if (y < h * .6f) finger = PointF(x, y) }
            MotionEvent.ACTION_MOVE -> if (finger != null) finger = PointF(x, y)
            MotionEvent.ACTION_CANCEL -> { held = false; finger = null }
            MotionEvent.ACTION_UP -> {
                held = false; finger = null
                val dx = x - downX; val dy = y - downY
                val tap = abs(dx) < 10 && abs(dy) < 10
                if (done) return true
                if (abs(dx) > 40 && abs(dx) > abs(dy)) go(i + if (dx > 0) 1 else -1)
                else if (tap && downY > controls) {
                    buzz()
                    if (y > controls + 66) { if (x < w / 2) { if (i < pages.size - 1) setDone(true) } else go(i - 1) }
                    else if (i == pages.size - 1) setDone(true) else go(i + 1)
                } else if (tap && e.eventTime - downAt < 300) go(i + if (x < w / 2) 1 else -1)
            }
        }
        return true
    }
}
