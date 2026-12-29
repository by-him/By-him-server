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
    Page("اعرف", "غلطك فين", "حل الامتحان وشوف نتيجتك، وراجع كل سؤال وقعت فيه قبل ما يتكرر.",
        0xFFFF3D7F.toInt(), 0xFFFFD0E0.toInt(), hex("ffd1e3 ff8a5c c81e63 ff5c93 c2255c 5b0a2e")),
    Page("مش فاهم ؟", "اسأل JIN", "ابعتله سؤالك في أي وقت، وهو يشرحهولك خطوة خطوة لحد ما يثبت معاك.",
        0xFFE8920C.toInt(), 0xFFFFF0C2.toInt(), hex("fff3c4 ffc93c d9870a f0a821 b86e08 4a2a04")),
    Page("تابع", "مستواك", "كل مادة قدامك بنسبة تقدمها، فتعرف أنت فين وتبدأ منين وتكمّل إيه.",
        0xFF6C63FF.toInt(), 0xFFD6D3FF.toInt(), hex("f5d0ff 8b83ff 4338ca 7c74ff 4f46e5 1e1b4b")),
    // صفحة التحديثات: العنوان والوصف بيتغيروا لما ينزل تحديث
    Page("التحديثات", "هنا", "أول ما ينزل تحديث جديد هتلاقيه هنا.",
        0xFF3B82F6.toInt(), 0xFFD6E6FF.toInt(), hex("d6e6ff 4d94ff 1d4ed8 3b82f6 1e40af 0b1a4a")))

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
    private val open = FloatArray(pages.size).also { it[0] = 1f }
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
    private val current get() = if (done) pages.size else i

    /** Name of the newer version, or null when there is none. */

    /** تفاصيل آخر تحديث متثبت: السطر الأول للعنوان والتاريخ، وبعده الإضافات. */
    private var installed = ""
    private var notes: List<Pair<String, String>>? = readNotes()
    var onCheck: () -> Unit = {}
    private var checking = false
    private var checkLabel = "دوّر على تحديث"
    private val spin = object : Runnable {
        override fun run() { if (checking) { scatter(10f); invalidate(); postDelayed(this, 700) } }
    }

    private fun check() {
        if (checking || checkLabel.startsWith("إنت")) return
        checking = true; checkLabel = "بيدوّر…"; post(spin)
        onCheck()
    }

    /** The search stays visible long enough to be seen, and says what it found. */
    fun checked(result: Int) {
        postDelayed({
            checking = false; removeCallbacks(spin)
            notes = readNotes()
            checkLabel = when {
                result < 0 -> "مفيش نت، جرّب تاني"
                result == 0 -> "إنت على آخر نسخة $installed"
                else -> "دوّر على تحديث"
            }
            describe(); invalidate()
            if (result == 0) postDelayed({
                checkLabel = "دوّر على تحديث"
                if (!done && i == pages.size - 1) setDone(true) else invalidate()
            }, 1800)
        }, 1600)
    }
    private var lift = 0f

    private fun readNotes(): List<Pair<String, String>>? = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        installed = info.versionName.orEmpty()
        @Suppress("DEPRECATION") val code = info.versionCode
        val raw = context.getSharedPreferences("byhim_update_state", Context.MODE_PRIVATE).getString("notes_$code", null)!!
        val j = if (raw.startsWith("{")) org.json.JSONObject(raw) else null
        val rows = raw.split('\n', '|').map { it.trim() }.filter { it.isNotEmpty() }
        val list = j?.getJSONArray("items")
        val items = if (list != null) List(list.length()) { list.getJSONObject(it).let { o -> parseTag(o.optString("tag")).first to o.optString("title") } }
            else rows.drop(1).map { "" to it }
        val shown = items.filter { it.second.isNotBlank() }.take(3)
        shown.map { it.first.ifBlank { "جديد" } to it.second }.ifEmpty { null }
    }.getOrNull()

    private fun showsNotes(n: Int) = n == pages.size - 1 && notes != null
    private val soon = listOf("قريب" to "محاضراتك مترتبة في مكانها",
        "قريب" to "امتحانات ومراجعة أغلاطك", "قريب" to "JIN يشرحلك خطوة خطوة")
    // صفحة التحديثات قبل ما يبقى فيه "آخر تحديث" متسجل
    private val updateInfo get() = listOf("تنبيه" to "إشعار أول ما ينزل تحديث",
        "سهل" to "بيتثبّت من جوه التطبيق", "نسختك" to "الإصدار $installed")
    private val features = listOf(
        listOf("محاضرات" to "شرح موادك في مكان واحد", "امتحانات" to "تحل وتعرف نتيجتك", "متابعة" to "مستواك قدامك على طول"),
        listOf("امتحن" to "اختبر نفسك بعد المذاكرة", "نتيجتك" to "تعرف درجتك وغلطاتك", "راجع" to "كل سؤال وقعت فيه"),
        listOf("اسأل" to "ابعت سؤالك في أي وقت", "افهم" to "شرح خطوة خطوة", "ثبّت" to "يكمّل معاك لحد ما تفهم"),
        listOf("موادك" to "نسبة تقدمك في كل مادة", "ابدأ" to "تعرف تبدأ منين", "كمّل" to "وإيه اللي لسه ناقصك"))
    private fun rows(n: Int) = when (n) {
        pages.size -> soon
        pages.size - 1 -> notes ?: updateInfo
        else -> features[n]
    }

    /** الشاشة كلها رسم، فده اللي TalkBack بيقراه. */
    private fun describe() {
        val n = current
        val text = rows(n)?.joinToString("، ") { "${it.first}: ${it.second}" }.orEmpty()
        val hint = if (done || i == pages.size - 1) checkLabel else "دوس مرتين للتالي، ودوس مطوّل للتخطي"
        contentDescription = "${titleA(n)} ${titleB(n)}. $text. $hint"
    }

    override fun performClick(): Boolean {
        super.performClick()
        if (done || i == pages.size - 1) check() else go(i + 1)
        return true
    }

    override fun performLongClick(): Boolean {
        if (!done && i < pages.size - 1) setDone(true)
        return true
    }

    override fun onWindowFocusChanged(focused: Boolean) {
        super.onWindowFocusChanged(focused)
        if (focused) { notes = readNotes(); describe(); invalidate() }
    }

    init {
        isFocusable = true; isClickable = true; isLongClickable = true
    }

    private fun titleA(n: Int) = if (showsNotes(n)) "الجديد" else if (n == pages.size) "لسه التطبيق" else pages[n].a
    private fun titleB(n: Int) = if (showsNotes(n)) "في $installed" else if (n == pages.size) "في البناء" else pages[n].b

    override fun onSizeChanged(nw: Int, nh: Int, ow: Int, oh: Int) {
        if (nw / d < 100 || nh / d < 100) return // مقاس صفر أو صغير جدًا بيقفل التطبيق
        w = nw / d; h = nh / d; screen.set(0f, 0f, w, h)
        shapes = (0..pages.size).map { shape(it) }
        backs = pages.mapIndexed { n, page -> back(page, n) }
        buildLayouts()
        describe()
    }

    private fun buildLayouts() {
        layouts = (0..pages.size).map { n ->
            val color = pages[min(n, pages.size - 1)].color
            val body = if (n == pages.size) "بنجهّزلك الباقي، استنّانا قريب."
                else pages[n].desc
            val tp = textPaint(400).apply {
                textSize = 13.5f
                shader = LinearGradient(w - 42, 0f, 24f, 0f, Color.WHITE, mix(color, .6f), Shader.TileMode.CLAMP)
            }
            tp to StaticLayout.Builder.obtain(body, 0, body.length, tp, (w - 66).toInt().coerceAtLeast(1))
                .setTextDirection(TextDirectionHeuristics.RTL).setLineSpacing(0f, 1.3f).build()
        }
    }

    private fun shape(n: Int): List<PointF> {
        val bw = w.toInt(); val bh = (h * .6f).toInt()
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val k = min(bw * .74f, bh * .62f) / 100
        c.translate(bw / 2f, bh * .57f); c.scale(k, k)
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
        fun ring(x: Float, y: Float, r: Float, width: Float) { line.strokeWidth = width; c.drawCircle(x, y, r, line) }
        when (n) {
            0 -> { // كتاب مفتوح
                for (q in listOf(1f, -1f)) c.drawPath(Path().apply {
                    moveTo(q * 3, -20f); quadTo(q * 26, -36f, q * 52, -26f); lineTo(q * 52, 28f)
                    quadTo(q * 26, 18f, q * 3, 34f); close()
                }, fill)
                cut(true)
                for (q in listOf(1f, -1f)) for (row in 0..2) stroke(3.5f, q * 13, -12f + row * 13, q * 42, -16f + row * 13)
                cut(false)
                spark(0f, -40f, 10f)
            }
            1 -> { // عدسة بتدوّر على الغلطة
                ring(-8f, -8f, 32f, 9f); stroke(12f, 17f, 17f, 42f, 42f)
                stroke(8f, -22f, -8f, -12f, 3f, 8f, -20f)
            }
            2 -> { // فقاعة JIN وهو بيكتب
                line.strokeWidth = 6f; c.drawRoundRect(-50f, -40f, 50f, 30f, 22f, 22f, line)
                poly(-30f, 29f, -12f, 29f, -34f, 47f)
                val t = Paint(fill).apply { typeface = face; textAlign = Paint.Align.CENTER; textSize = 34f; fontVariationSettings = "'wght' 700" }
                c.drawText("JIN", 0f, 1f, t)
                for (q in -1..1) c.drawCircle(q * 17f, 17f, 5.5f, fill)
            }
            3 -> { // أعمدة التقدم
                listOf(20f, 38f, 56f, 76f).forEachIndexed { k, tall -> c.drawRoundRect(-48f + k * 26, 40f - tall, -30f + k * 26, 40f, 6f, 6f, fill) }
                stroke(4f, -52f, 48f, 52f, 48f)
            }
            4 -> { // موبايل بينزّل التحديث
                line.strokeWidth = 6f; c.drawRoundRect(-30f, -50f, 30f, 50f, 12f, 12f, line)
                stroke(5f, -8f, -40f, 8f, -40f)
                stroke(9f, 0f, -22f, 0f, 14f); stroke(9f, -13f, 2f, 0f, 16f, 13f, 2f)
                stroke(6f, -14f, 33f, 14f, 33f)
            }
            else -> { // ترسين شغالين: تحت البناء
                fun gear(x: Float, y: Float, r: Float, teeth: Int) {
                    ring(x, y, r - 7, r * .34f)
                    for (k in 0 until teeth) {
                        val a = k * 2 * PI.toFloat() / teeth
                        stroke(r * .3f, x + cos(a) * (r - 4), y + sin(a) * (r - 4), x + cos(a) * (r + 3), y + sin(a) * (r + 3))
                    }
                }
                gear(-16f, 10f, 30f, 9); gear(30f, -27f, 18f, 7)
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
        val bmp = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); val g = page.g
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        fun fill(s: Shader) { p.shader = s; c.drawRect(0f, 0f, w, h, p) }
        fun oval(x: Float, y: Float, rx: Float, ry: Float, color: Int, stop: Float) =
            fill(RadialGradient(0f, 0f, 1f, intArrayOf(color, color, alpha(color, 0f)), floatArrayOf(0f, stop, 1f), Shader.TileMode.CLAMP)
                .apply { setLocalMatrix(Matrix().apply { setScale(w * rx, h * ry); postTranslate(w * x, h * y) }) })
        fill(LinearGradient(0f, 0f, 0f, h, intArrayOf(g[3], g[4], g[5], Color.BLACK), floatArrayOf(0f, .25f, .5f, .74f), Shader.TileMode.CLAMP))
        oval(.5f, .29f, .9f, .27f, g[2], .3f)
        oval(.05f, .03f, .75f, .30f, g[1], 0f)
        oval(.95f, .10f, .70f, .28f, g[0], 0f)
        fill(LinearGradient(0f, 0f, 0f, h, intArrayOf(0, 0x80000000.toInt(), Color.BLACK), floatArrayOf(.45f, .62f, .8f), Shader.TileMode.CLAMP))
        fill(RadialGradient(w / 2, h * .3f, w * .6f, 0x33000000, 0, Shader.TileMode.CLAMP))
        return bmp
    }

    private fun scatter(force: Float) = dots.forEach {
        it.vx += (Random.nextFloat() - .5f) * force; it.vy += (Random.nextFloat() - .5f) * force
    }

    private fun go(n: Int) {
        val next = n.coerceIn(0, pages.size - 1)
        if (next == i) return
        prev = current; old = i; i = next; progress = 0f; changed = now; scatter(12f); describe(); invalidate()
    }

    private fun setDone(value: Boolean) { prev = current; old = i; done = value; progress = 0f; changed = now; scatter(12f); describe(); invalidate() }

    /** زر الرجوع في الموبايل. */
    fun back(): Boolean {
        if (done) setDone(false) else if (i > 0) go(i - 1) else return false
        return true
    }

    override fun onDraw(c: Canvas) {
        if (backs.isEmpty()) return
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

        val barY = h - bottom - 54
        // صفحة آخر تحديث فيها سطور أكتر، فالنص كله بيطلع لفوق
        val list = rows(current)
        val extra = if (list != null) max(0f, list.size * 48f - 44f) else 0f
        lift += (extra - lift) * (1 - .8f.pow(step))
        val descTop = barY - 116 - lift
        val titleY = descTop - 22
        val brandY = titleY - 48
        val right = w - 42

        // الخلفية: تنور بعد ما الاسم يقرب يوصل
        val light = smooth((age - 1.25f) / 1.3f)
        val cross = smooth((time - changed) / 600f)
        if (cross < 1 && old != i) { image.alpha = (light * 255).toInt(); c.drawBitmap(backs[old], null, screen, image) }
        image.alpha = (light * (if (old != i) cross else 1f) * 255).toInt()
        c.drawBitmap(backs[i], null, screen, image)

        val since = if (changed == 0L) age - 1.55f else (time - changed) / 1000f
        val tileH = if (h < 720) 46f else 60f
        val tilesTop = brandY - 24 - tileH
        val artTop = max((rootWindowInsets?.systemWindowInsetTop ?: 0) / d, 28f) + 54
        drawDots(c, time, step, smooth((age - 1.35f) / .6f), artTop, tilesTop - 8, since)
        tiles(c, tilesTop, tileH, since, time)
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
            // الدخول: الحروف جاية كبيرة ومتفرقة من فوق وتحت وبتتلمّ مكانها
            val away = 1 - t
            c.save()
            c.translate(away * (cursor + widths[k] / 2 - total / 2) * 1.4f, away * if (k % 2 == 0) -90f else 90f)
            c.scale(1 + away * 1.6f, 1 + away * 1.6f, cursor + widths[k] / 2, -14f)
            c.drawText(word, k, k + 1, cursor, roll * side * 30, semi)
            c.restore()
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
        val target = descTop + if (list != null) list.size * 48f - 8 else desc.getLineBaseline(desc.lineCount - 1) + 4f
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

        if (!done) controls(c, time, age, step, barY) else doneButton(c, time, barY)
        c.restore()
        if (!done && !held && age > 2.4f) {
            progress = min(1f, progress + step / 480f)
            if (progress >= 1 && i < pages.size - 1) go(i + 1)
        }
        // نوقف الرسم لما الشاشة تسكن علشان البطارية، وأي لمسة تشغّله تاني
        if (held || (!done && progress < 1f) || time - maxOf(changed, touched) < 20000) postInvalidateOnAnimation()
    }

    private fun title(c: Canvas, n: Int, y: Float, right: Float, size: Float, since: Float, dir: Float, leaving: Boolean) {
        val color = pages[min(n, pages.size - 1)].color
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
        part(titleA(n), regular, Color.WHITE, soft)
        part(titleB(n), bold, soft, mix(color, .75f))
        c.restore()
    }

    private fun body(c: Canvas, n: Int, top: Float, since: Float, dir: Float, leaving: Boolean) {
        if (showsNotes(n) && now - born < 2200) return // not over the black splash
        val list = rows(n)
        if (list != null) return cards(c, list, pages[min(n, pages.size - 1)].color, top, since, dir, leaving)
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

    private fun cards(c: Canvas, list: List<Pair<String, String>>, color: Int, top: Float, since: Float, dir: Float, leaving: Boolean) {
        list.forEachIndexed { k, (tag, title) ->
            val t = if (leaving) smooth(since / .2f) else ease((since - k * .09f) / .55f)
            val a = if (leaving) 1 - t else t
            val y = top + dir * (if (leaving) t else 1 - t) * 18 + k * 48
            val right = w - 42
            paint.shader = null; paint.color = alpha(Color.WHITE, .09f * a)
            c.drawRoundRect(24f, y, right, y + 40, 20f, 20f, paint)
            semi.shader = null; semi.textSize = 11.5f; semi.textAlign = Paint.Align.CENTER
            val tagW = semi.measureText(tag) + 20
            paint.color = alpha(color, .35f * a)
            c.drawRoundRect(32f, y + 8, 32 + tagW, y + 32, 12f, 12f, paint)
            semi.color = alpha(Color.WHITE, a)
            c.drawText(tag, 32 + tagW / 2, y + 24, semi)
            regular.shader = null; regular.textSize = 13.5f; regular.textAlign = Paint.Align.RIGHT
            regular.color = alpha(Color.WHITE, a)
            val fit = android.text.TextUtils.ellipsize(title, regular, right - 56 - tagW, android.text.TextUtils.TruncateAt.END)
            c.drawText(fit.toString(), right - 14, y + 25, regular)
        }
    }

    private fun chip(c: Canvas, label: String, left: Float, y: Float, a: Float) {
        paint.shader = null; paint.color = alpha(Color.WHITE, .08f * a)
        c.drawRoundRect(left, y - 17, left + 72, y + 17, 17f, 17f, paint)
        semi.textSize = 13.5f; semi.shader = null; semi.textAlign = Paint.Align.CENTER
        semi.color = alpha(Color.WHITE, .7f * a)
        c.drawText(label, left + 36, y + 5, semi)
    }

    private fun drawDots(c: Canvas, time: Long, step: Float, shown: Float, areaTop: Float, areaBottom: Float, since: Float) {
        val targets = shapes[current]
        if (shown <= 0f || targets.isEmpty()) return
        val clock = time % 1_000_000
        // k: مقاس وحدة الرسمة جوه الصورة، وfit بيصغّرها على قد المساحة
        val bw = w.toInt(); val bh = (h * .6f).toInt()
        val k0 = min(bw * .74f, bh * .62f) / 100
        val fit = ((areaBottom - areaTop) / (108 * k0)).coerceIn(.2f, 1f)
        val mid = bh * .57f
        val center = (areaTop + areaBottom) / 2
        // الحركة الخاصة بالصفحة بتبدأ بعد ما النقط تتجمع
        val play = smooth((since - .5f) / .8f)
        val sec = clock / 1000f
        val damp = .85f.pow(step)
        val spot = PointF()
        dots.forEachIndexed { k, p ->
            val q = targets[k % targets.size]
            p.vx += (w / 2 + (q.x - bw / 2f) * fit + sin(clock / 700f + p.phase) * 1.3f - p.x) * .014f * step
            p.vy += (center + (q.y - mid) * fit + cos(clock / 800f + p.phase) * 1.3f - p.y) * .014f * step
            finger?.let {
                val dx = p.x - it.x; val dy = p.y - it.y; val s = dx * dx + dy * dy
                if (s < 4900) { val f = (4900 - s) / 4900 * 3 * step / max(sqrt(s), 1f); p.vx += dx * f; p.vy += dy * f }
            }
            p.vx *= damp; p.vy *= damp; p.x += p.vx * step; p.y += p.vy * step
        }
        for (group in groups) {
            var n = 0
            for (k in group) {
                val q = targets[k % targets.size]
                motion(current, (q.x - bw / 2f) / k0, (q.y - mid) / k0, sec)
                buffer[n++] = dots[k].x + moved.x * k0 * fit * play
                buffer[n++] = dots[k].y + moved.y * k0 * fit * play
            }
            val first = dots[group[0]]
            point.strokeWidth = 1.4f + first.size * .65f
            point.color = alpha(if (first.color == 1) pages[i].tint else Color.WHITE,
                shown * (.72f + .28f * sin(clock / 500f + (group[0] % 5) * 1.25f)))
            c.drawPoints(buffer, 0, n, point)
        }
    }

    private val moved = PointF()

    /** إزاحة النقطة (بوحدات الرسمة) حسب حركة كل صفحة. */
    private fun motion(page: Int, x: Float, y: Float, t: Float) {
        moved.set(0f, 0f)
        fun spin(cx: Float, cy: Float, a: Float) {
            val dx = x - cx; val dy = y - cy
            moved.set(cx + dx * cos(a) - dy * sin(a) - x, cy + dx * sin(a) + dy * cos(a) - y)
        }
        when (page) {
            0 -> moved.y = sin(t * 2.6f - abs(x) * .09f) * abs(x) / 52 * 6 // الصفحات بترفرف
            1 -> moved.set(cos(t * 1.6f) * 7, sin(t * 1.6f) * 6) // العدسة بتلف وتدوّر
            2 -> if (y in 10f..24f && abs(x) < 24f) moved.y = -max(0f, sin(t * 5f - (x + 24) / 11)) * 7 // بيكتب
            3 -> if (y < 41f) moved.y = (40 - y) * .16f * (1 - sin(t * 2f + floor((x + 52) / 26) * 1.3f)) // الأعمدة بتطلع وتنزل
            4 -> if (abs(x) < 18f && y > -28f && y < 22f) moved.y = (t * 1.1f % 1f) * 14 - 7 // السهم نازل
            else -> { // كل ترس حوالين مركزه
                val small = (x - 30) * (x - 30) + (y + 27) * (y + 27) < 25 * 25
                if (small) spin(30f, -27f, -t * 1.1f) else spin(-16f, 10f, t * .66f)
            }
        }
    }

    private val tileText = listOf(
        listOf("1" to "ذاكر", "2" to "امتحن", "3" to "تابع"),
        listOf("7×8" to "مثال سؤال", "54 ✕" to "إجابتك", "56 ✓" to "الصح"),
        listOf("ليه؟" to "تسأل", "خطوة" to "يشرح", "فهمت" to "تثبّت"),
        listOf("82%" to "عربي (مثال)", "64%" to "إنجليزي", "47%" to "رياضيات"),
        listOf("1" to "يوصلك إشعار", "2" to "تنزّل", "3" to "تثبّت"),
        listOf("جاهز" to "التحديثات", "قريب" to "المحاضرات", "قريب" to "JIN"))

    /** تلات كروت تحت الرسمة، من اليمين للشمال، وكل صفحة ليها حركتها. */
    private fun tiles(c: Canvas, top: Float, tall: Float, since: Float, time: Long) {
        val n = current
        val color = pages[min(n, pages.size - 1)].color
        val width = (w - 48 - 16) / 3
        val sec = time % 1_000_000 / 1000f
        val turn = (sec / 1.1f).toInt() % 3
        tileText[n].forEachIndexed { k, (value, label) ->
            val t = ease((since - .25f - k * .12f) / .5f)
            if (t <= 0f) return@forEachIndexed
            val right = w - 24 - k * (width + 8)
            val lit = (n == 0 || n == 2 || n == 4) && k == turn
            var y = top + (1 - t) * 22
            var x = right - width
            var shown = value
            if (lit) y -= 4f
            if (n == 1 && k == 1 && since < 1.6f) x += sin(since * 30) * 3 // الغلط بيتهز
            if (n == 3) { // النسب بتعدّ
                val full = value.dropLast(1).toInt()
                shown = "${(full * smooth((since - .3f) / 1.1f)).toInt()}%"
            }
            if (n == 5 && k > 0) y += sin(sec * 2 + k) * 3 // اللي لسه جاي بيعوم
            paint.shader = null
            paint.color = if (lit || (n == 1 && k == 2) || (n == 5 && k == 0)) alpha(color, .5f * t) else alpha(Color.WHITE, .09f * t)
            c.drawRoundRect(x, y, x + width, y + tall, 18f, 18f, paint)
            semi.shader = null; semi.textAlign = Paint.Align.CENTER
            semi.textSize = if (tall < 50) 15f else 19f; semi.color = alpha(Color.WHITE, t)
            c.drawText(shown, x + width / 2, y + tall * .48f, semi)
            regular.shader = null; regular.textAlign = Paint.Align.CENTER
            regular.textSize = 11f; regular.color = alpha(Color.WHITE, .75f * t)
            c.drawText(label, x + width / 2, y + tall * .82f, regular)
        }
    }

    private fun controls(c: Canvas, time: Long, age: Float, step: Float, barY: Float) {
        val enter = ease((age - 1.9f) / .7f)
        val color = pages[i].color
        val blend = 1 - .8f.pow(step)
        for (k in open.indices) open[k] += ((if (k == i) 1f else 0f) - open[k]) * blend
        val pill = w - 48 - (pages.size - 1) * 17f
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
                if (i == pages.size - 1) c.drawText(checkLabel, r.centerX(), y + 5, semi)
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
        if (i < pages.size - 1) glass(c, ease((age - 2.05f) / .7f))
    }

    /** صفحة "في البناء": من غير الزرار ده الطالب بيقف قدام شاشة مفيهاش أي حاجة يعملها. */
    private fun doneButton(c: Canvas, time: Long, barY: Float) {
        val a = ease((time - changed) / 700f)
        val r = RectF(24f, barY - 26, w - 24, barY + 26)
        paint.shader = null; paint.color = alpha(pages.last().color, .85f * a)
        c.drawRoundRect(r, 26f, 26f, paint)
        semi.textSize = 14f; semi.shader = null; semi.textAlign = Paint.Align.CENTER
        semi.color = alpha(Color.WHITE, a)
        c.drawText(checkLabel, r.centerX(), barY + 5, semi)
        ripple(c, r, time)
    }

    private val frost = Glass()
    private val skip = RectF()

    private fun glass(c: Canvas, a: Float) {
        val top = max((rootWindowInsets?.systemWindowInsetTop ?: 0) / d, 28f) + 12
        skip.set(20f, top, 92f, top + 34)
        if (a <= 0f) return
        frost.draw(c, skip, a) { m ->
            val cross = smooth((now - changed) / 600f)
            image.alpha = 255
            if (cross < 1 && old != i) m.drawBitmap(backs[old], null, screen, image)
            image.alpha = ((if (old != i) cross else 1f) * 255).toInt()
            m.drawBitmap(backs[i], null, screen, image)
        }
        semi.textSize = 13f; semi.shader = null; semi.textAlign = Paint.Align.CENTER
        semi.color = alpha(Color.WHITE, a)
        c.drawText("تخطي", skip.centerX(), skip.centerY() + 4.5f, semi)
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
        val controls = h - (rootWindowInsets?.systemWindowInsetBottom ?: 0) / d - 92
        when (e.action) {
            MotionEvent.ACTION_DOWN -> { ripX = x; ripY = y; if (y > controls && y < controls + 66) ripAt = SystemClock.uptimeMillis(); downX = x; downY = y; downAt = e.eventTime; held = true; if (y < h * .6f) finger = PointF(x, y) }
            MotionEvent.ACTION_MOVE -> if (finger != null) finger = PointF(x, y)
            MotionEvent.ACTION_CANCEL -> { held = false; finger = null }
            MotionEvent.ACTION_UP -> {
                held = false; finger = null
                val dx = x - downX; val dy = y - downY
                val tap = abs(dx) < 10 && abs(dy) < 10
                if (done) {
                    if (tap && downY > controls) { buzz(); check() }
                    else if (dx < -40 && abs(dx) > abs(dy)) setDone(false)
                    return true
                }
                if (tap && i < pages.size - 1 && skip.contains(downX, downY)) { buzz(); setDone(true) }
                else if (abs(dx) > 40 && abs(dx) > abs(dy)) go(i + if (dx > 0) 1 else -1)
                else if (tap && downY > controls) {
                    buzz()
                    if (i < pages.size - 1) go(i + 1) else check()
                } else if (tap && e.eventTime - downAt < 300) go(i + if (x < w / 2) 1 else -1)
            }
        }
        return true
    }
}
