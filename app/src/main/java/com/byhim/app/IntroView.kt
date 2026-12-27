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
        0xFF12B886.toInt(), 0xFFC9FFE9.toInt(), hex("d9fff0 3ee6b0 0b7a57 2fcf9a 0d7a58 06301f")))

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
    private var update: String? = null
    var onUpdate: () -> Unit = {}

    /** تفاصيل آخر تحديث متثبت: السطر الأول للعنوان والتاريخ، وبعده الإضافات. */
    private var installed = ""
    private var notes: String? = readNotes()
    private var lift = 0f
    private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun readNotes(): String? = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        installed = info.versionName.orEmpty()
        @Suppress("DEPRECATION") val code = info.versionCode
        val raw = context.getSharedPreferences("byhim_update_state", Context.MODE_PRIVATE).getString("notes_$code", null)!!
        val j = if (raw.startsWith("{")) org.json.JSONObject(raw) else null
        val rows = raw.split('\n', '|').map { it.trim() }.filter { it.isNotEmpty() }
        val list = j?.getJSONArray("items")
        val title = j?.optString("title") ?: rows.first()
        val items = if (list != null) List(list.length()) { list.getJSONObject(it).optString("title") } else rows.drop(1)
        val months = "يناير فبراير مارس أبريل مايو يونيو يوليو أغسطس سبتمبر أكتوبر نوفمبر ديسمبر".split(' ')
        val day = java.util.Calendar.getInstance()
        val published = j?.optString("date").orEmpty().split('-').mapNotNull { it.toIntOrNull() }
        if (published.size == 3) day.set(published[0], published[1] - 1, published[2]) else day.timeInMillis = info.lastUpdateTime
        val date = "${day.get(java.util.Calendar.DAY_OF_MONTH)} ${months[day.get(java.util.Calendar.MONTH)]} ${day.get(java.util.Calendar.YEAR)}"
        fun short(s: String) = if (s.length > 38) s.take(37) + "…" else s
        val shown = items.filter { it.isNotBlank() }
        (listOf("${short(title)}  ·  $date") + shown.take(3).map { "• " + short(it) } +
            listOfNotNull(if (shown.size > 3) "وكمان ${shown.size - 3} تغييرات" else null)).joinToString("\n")
    }.getOrNull()

    private fun showsNotes(n: Int) = n == pages.size - 1 && update == null && notes != null

    // التحديث كله بيحصل في صفحة "التحديثات"
    private var job: UpdateView? = null
    private var jobKey = ""
    private var from: String? = null
    private var morphAt = 0L
    private val words = HashMap<String, List<PointF>>()
    private val loading get() = job?.state.let {
        it == UpdateView.State.CHECKING || it == UpdateView.State.DOWNLOADING ||
            it == UpdateView.State.VERIFYING || it == UpdateView.State.INSTALLING
    }

    private fun jump() {
        if (done) { done = false; prev = pages.size; old = i }
        if (i == pages.size - 1) scatter(16f) else { old = i; prev = i; i = pages.size - 1; scatter(16f) }
        progress = 0f; changed = now; touched = now
        if (w > 0) buildLayouts()
        invalidate()
    }

    /** تحديث جديد: الطالب يتنقل للصفحة ديت مهما كان فين. */
    fun showUpdate(screen: UpdateView?) {
        job = screen
        if (screen == null) { update = null; if (w > 0) buildLayouts(); invalidate(); return }
        update = screen.toVersion; from = null
        jump()
    }

    /** أول فتح بعد التثبيت: الرقم القديم يتحول للجديد. */
    fun checkUpdated() {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        @Suppress("DEPRECATION") val code = info.versionCode
        val name = info.versionName ?: return
        val prefs = context.getSharedPreferences("byhim_update_state", Context.MODE_PRIVATE)
        if (prefs.getInt("seen", 0) == code) return
        val before = prefs.getString("seenName", null)
        prefs.edit().putInt("seen", code).putString("seenName", name).apply()
        if (info.firstInstallTime == info.lastUpdateTime) return
        val parts = name.split('.')
        from = before ?: if (parts.size == 2) parts[0] + "." + max(0, (parts[1].toIntOrNull() ?: 1) - 1).toString().padStart(parts[1].length, '0') else name
        jump()
    }

    private fun word(text: String, part: String, skip: Int): List<PointF> = words.getOrPut("$text|$part|$skip") {
        val bw = w.toInt(); val bh = (h * .6f).toInt()
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val p = textPaint(700).apply { color = Color.WHITE; textSize = 100f }
        p.textSize = min(100f * bw * .82f / max(1f, p.measureText(text)), bh * .4f)
        val x = (bw - p.measureText(text)) / 2 + p.measureText(text, 0, skip)
        Canvas(bmp).drawText(part, x, bh * .57f - (p.ascent() + p.descent()) / 2, p)
        val px = IntArray(bw * bh); bmp.getPixels(px, 0, bw, 0, 0, bw, bh); bmp.recycle()
        val out = ArrayList<PointF>()
        for (y in 0 until bh step 3) for (cx in 0 until bw step 3) if (px[y * bw + cx] ushr 24 > 128) out.add(PointF(cx.toFloat(), y.toFloat()))
        out.shuffle(); out
    }

    /** مكان النقطة وقت التحديث، أو null لو الصفحة بشكلها العادي. */
    private fun updateTarget(k: Int, clock: Long, out: PointF): Boolean {
        if (current != pages.size - 1) return false
        val before = from
        val screen = job
        if (before != null) {
            val t = now - morphAt
            val after = installed
            var n = 0
            while (n < before.length - 1 && n < after.length - 1 && before[n] == after[n]) n++
            val cut = dots.size * n / max(1, after.length)
            val text = if (t < 2600) before else after
            val fixed = k < cut
            if (!fixed && t in 2600L..4000L) {
                val r = Random(k * 31 + 7)
                out.set(r.nextFloat() * w, h * (.08f + .42f * r.nextFloat())); return true
            }
            val pts = if (fixed) word(after, after.substring(0, n), 0) else word(text, text.substring(min(n, text.length)), min(n, text.length))
            if (pts.isEmpty()) return false
            out.set(pts[k % pts.size]); return true
        }
        if (screen == null) return false
        if (loading) {
            val part = k.toFloat() / dots.size
            val fill = if (screen.state == UpdateView.State.DOWNLOADING) screen.fraction else 1f
            val joined = part <= fill
            val angle = part * 6.2832f - 1.5708f + if (joined) 0f else clock % 100000 / 900f
            val radius = w * .3f + (k % 7 - 3) * (if (joined) 2.2f else 11f)
            out.set(w / 2 + cos(angle) * radius, h * .6f * .52f + sin(angle) * radius); return true
        }
        val pts = word(screen.toVersion, screen.toVersion, 0)
        if (pts.isEmpty()) return false
        out.set(pts[k % pts.size]); return true
    }

    private fun jobLabel(screen: UpdateView) = when (screen.state) {
        UpdateView.State.AVAILABLE -> "حدّث دلوقتي"
        UpdateView.State.CHECKING -> "ثواني…"
        UpdateView.State.DOWNLOADING -> "إلغاء التنزيل"
        UpdateView.State.VERIFYING -> "بنتأكد من الملف…"
        UpdateView.State.PERMISSION -> "افتح الإعدادات"
        UpdateView.State.READY -> "ثبّت النسخة"
        UpdateView.State.INSTALLING -> "بنثبّت…"
        UpdateView.State.FAILED -> "جرّب تاني"
    }

    /** بيتنادى كل فريم: يتابع حالة التنزيل. */
    private fun sync() {
        if (from != null) {
            if (born == 0L || now - born < 1700) morphAt = now
            else if (now - morphAt > 7000) { from = null; changed = now; buildLayouts() }
        }
        val screen = job ?: return
        val key = "${screen.state}|${screen.detail}|${screen.toVersion}"
        if (key == jobKey) return
        if (!jobKey.startsWith("${screen.state}|")) scatter(14f)
        jobKey = key; update = screen.toVersion; buildLayouts()
    }

    fun setUpdate(version: String?) {
        val fresh = readNotes()
        if (fresh != notes) { notes = fresh; if (w > 0) buildLayouts(); touched = now; invalidate() }
        if (version == update) return
        update = version
        if (w > 0) buildLayouts()
        if (!done && i == pages.size - 1) { prev = current; old = i; changed = now; scatter(12f) }
        touched = now; invalidate()
    }

    private fun titleA(n: Int) = if (n == pages.size - 1 && from != null) "اتحدّثت" else if (n == pages.size - 1 && loading) "بنحمّل" else if (showsNotes(n)) "آخر تحديث" else if (n == pages.size) "لسه التطبيق" else if (n == pages.size - 1 && update != null) "فيه تحديث" else pages[n].a
    private fun titleB(n: Int) = if (n == pages.size - 1 && from != null) "خلاص" else if (n == pages.size - 1 && loading) "التحديث" else if (showsNotes(n)) installed else if (n == pages.size) "في البناء" else if (n == pages.size - 1 && update != null) "جديد" else pages[n].b

    override fun onSizeChanged(nw: Int, nh: Int, ow: Int, oh: Int) {
        w = nw / d; h = nh / d; screen.set(0f, 0f, w, h)
        shapes = (0..pages.size).map { shape(it) }
        backs = pages.mapIndexed { n, page -> back(page, n) }
        buildLayouts()
    }

    private fun buildLayouts() {
        layouts = (0..pages.size).map { n ->
            val color = pages[min(n, pages.size - 1)].color
            val body = if (n == pages.size) "بنجهّزلك الباقي، استنّانا قريب."
                else if (n == pages.size - 1 && job?.state == UpdateView.State.PERMISSION) "اسمح لـ BY HIM يثبّت التطبيقات وارجع هنا."
                else if (n == pages.size - 1 && job != null && (loading || job?.state == UpdateView.State.FAILED)) job!!.detail
                else if (n == pages.size - 1 && update != null) "الإصدار $update جاهز."
                else if (showsNotes(n)) notes!!
                else pages[n].desc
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
            4 -> { // سهم تنزيل
                stroke(13f, 0f, -42f, 0f, 8f); poly(-24f, 2f, 24f, 2f, 0f, 30f)
                stroke(9f, -38f, 22f, -38f, 42f, 38f, 42f, 38f, 22f)
            }
            5 -> { // ترس: تحت البناء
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
        val next = if (job?.required == true) pages.size - 1 else n.coerceIn(0, pages.size - 1)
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
        sync()
        c.drawColor(Color.BLACK)
        c.save(); c.scale(d, d)

        val barY = h - bottom - 54
        // صفحة آخر تحديث فيها سطور أكتر، فالنص كله بيطلع لفوق
        val extra = if (current == pages.size - 1 && layouts.isNotEmpty()) max(0f, layouts[current].second.height - 36f) else 0f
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

        if (showsNotes(current) && age > 2.2f) {
            cardPaint.color = 0x99101514.toInt()
            c.drawRoundRect(20f, descTop - 14, w - 20, descTop + layouts[current].second.height + 14, 18f, 18f, cardPaint)
        }
        drawDots(c, time, step, smooth((age - 1.35f) / .6f))
        job?.let {
            if (current == pages.size - 1 && it.state == UpdateView.State.DOWNLOADING) {
                bold.textSize = 34f; bold.shader = null; bold.textAlign = Paint.Align.CENTER; bold.color = Color.WHITE
                c.drawText("${(it.fraction * 100).toInt()}%", w / 2, h * .6f * .52f + 12, bold)
            }
        }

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

        if (!done) controls(c, time, age, step, barY)
        c.restore()
        if (!done && !held && age > 2.4f) {
            progress = min(1f, progress + step / 360f)
            if (progress >= 1 && i < pages.size - 1) go(i + 1)
        }
        // نوقف الرسم لما الشاشة تسكن علشان البطارية، وأي لمسة تشغّله تاني
        if (job != null || from != null || held || (!done && progress < 1f) || time - maxOf(changed, touched) < 4000) postInvalidateOnAnimation()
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
        val spot = PointF()
        dots.forEachIndexed { k, p ->
            val q = if (updateTarget(k, clock, spot)) spot else targets[k % targets.size]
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
                if (i == pages.size - 1) c.drawText(job?.let { jobLabel(it) } ?: if (update != null) "حدّث دلوقتي" else "يلا نبدأ", r.centerX(), y + 5, semi)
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
                if (done) return true
                if (tap && i < pages.size - 1 && skip.contains(downX, downY)) { buzz(); setDone(true) }
                else if (abs(dx) > 40 && abs(dx) > abs(dy)) go(i + if (dx > 0) 1 else -1)
                else if (tap && downY > controls) {
                    buzz()
                    val screen = job
                    if (i < pages.size - 1) go(i + 1)
                    else if (screen?.state == UpdateView.State.DOWNLOADING) screen.onSecondary()
                    else if (update != null) onUpdate() else setDone(true)
                } else if (tap && e.eventTime - downAt < 300) go(i + if (x < w / 2) 1 else -1)
            }
        }
        return true
    }
}
