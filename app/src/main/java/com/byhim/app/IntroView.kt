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

private class Page(val a: String, val b: String, val desc: String, val color: Int)

// ألوان صريحة: كل صفحة ليها لون واضح
private val pages = listOf(
    Page("كل مذاكرتك", "في مكانها", "محاضراتك وامتحاناتك ومتابعة مستواك كلها قدامك، من غير ما تدوّر بين الجروبات واللينكات.",
        0xFFD98E3F.toInt()),
    Page("اعرف", "غلطك فين", "حل الامتحان وشوف نتيجتك، وراجع كل سؤال وقعت فيه قبل ما يتكرر.",
        0xFF4FA94D.toInt()),
    Page("مش فاهم ؟", "اسأل جين", "ابعتله سؤالك في أي وقت، وهو يشرحهولك خطوة خطوة لحد ما يثبت معاك.",
        0xFFE86A9A.toInt()),
    Page("تابع", "مستواك", "كل مادة قدامك بنسبة تقدمها، فتعرف أنت فين وتبدأ منين وتكمّل إيه.",
        0xFF3F7FD6.toInt()),
    // صفحة التحديثات: العنوان والوصف بيتغيروا لما ينزل تحديث
    Page("التحديثات", "هنا", "أول ما ينزل تحديث جديد هتلاقيه هنا.",
        0xFF2F9DB0.toInt()))

/** كل الرسم بوحدة dp. التقيل (الخلفيات والأشكال والنص) بيتجهز مرة واحدة. */
class IntroView(context: Context) : View(context) {
    private val d = resources.displayMetrics.density
    private val face = resources.getFont(R.font.readex)
    private fun textPaint(weight: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face; fontVariationSettings = "'wght' $weight"
    }
    private val regular = textPaint(400); private val semi = textPaint(600); private val bold = textPaint(700)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val art = PixelScene(resources).also { it.onBuzz = { performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS) } }
    private val image = Paint()
    private var backs = emptyList<Bitmap>()
    private var layouts = emptyList<Pair<TextPaint, StaticLayout>>()
    private var w = 0f; private var h = 0f; private var bottom = 0f
    private val screen = RectF()
    // عناصر بتتعمل مرة وتتستخدم تاني بدل ما تتعمل في كل فريم
    private val button = RectF()
    private val topFade = LinearGradient(0f, 0f, 0f, 96f, 0xA0000000.toInt(), 0, Shader.TileMode.CLAMP)
    private var tintFade: LinearGradient? = null
    private var tintFadeTop = 0f
    private var letters: FloatArray? = null

    private var i = 0; private var old = 0; private var done = false
    // لون صفحة "قريبًا" من ليلها
    private fun themeColor(n: Int) = if (n >= pages.size) 0xFF8A62C4.toInt() else pages[n].color
    private var born = 0L; private var changed = 0L; private var last = 0L
    private var progress = 0f
    private val open = FloatArray(pages.size).also { it[0] = 1f }
    private var downX = 0f; private var downY = 0f; private var downAt = 0L
    private var held = false
    private var buzzAt = 0L
    private var touched = 0L
    private var prev = 0
    private var lineEnd = 0f
    private var finger: PointF? = null
    private var travel = 0f; private var moveX = 0f; private var moveY = 0f
    private var artBottom = 0f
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
        override fun run() { if (checking) { art.scatter(10f); invalidate(); postDelayed(this, 700) } }
    }

    private fun check() {
        if (checking || checkLabel.startsWith("إنت")) return
        checking = true; checkAt = now; answerAt = 0L; checkLabel = "بيدوّر…"; post(spin)
        onCheck()
    }

    /** The search stays visible long enough to be seen, and says what it found. */
    fun checked(result: Int) {
        answerFrom = checkFill(); answerAt = now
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
    private var checkAt = 0L; private var answerAt = 0L; private var answerFrom = 0f
    /** الزرار بيتملي وهو بيدوّر، ويكمل للآخر لما الرد ييجي. */
    private fun checkFill(): Float = when {
        !checking -> if (checkLabel.startsWith("إنت")) 1f else 0f
        answerAt == 0L -> min(.8f, (now - checkAt) / 4000f)
        else -> answerFrom + (1 - answerFrom) * min(1f, (now - answerAt) / 1500f)
    }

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
    // الكروت بتظهر بس لما يكون فيه "الجديد" في آخر تحديث
    private fun rows(n: Int) = if (showsNotes(n)) notes else null

    /** الشاشة كلها رسم، فده اللي TalkBack بيقراه. */
    private fun describe() {
        val n = current
        val text = rows(n)?.joinToString("، ") { "${it.first}: ${it.second}" }.orEmpty()
        val hint = if (done || i == pages.size - 1) checkLabel else "دوس مرتين للتالي، ودوس مطوّل للتخطي"
        contentDescription = "${titleA(n)} ${titleB(n)}. $text ${if (showsNotes(n)) "" else pages.getOrNull(n)?.desc ?: "بنجهّزلك الباقي، استنّانا قريب."}. $hint"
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
        backs = pages.map { back(it.color) }
        buildLayouts()
        describe()
    }

    private fun buildLayouts() {
        layouts = (0..pages.size).map { n ->
            val color = themeColor(n)
            val body = if (n == pages.size) "بنجهّزلك الباقي، استنّانا قريب."
                else pages[n].desc
            val tp = textPaint(400).apply {
                textSize = 14.5f
                shader = LinearGradient(w - 42, 0f, 24f, 0f, Color.WHITE, mix(color, .6f), Shader.TileMode.CLAMP)
            }
            tp to StaticLayout.Builder.obtain(body, 0, body.length, tp, (w - 66).toInt().coerceAtLeast(1))
                .setTextDirection(TextDirectionHeuristics.RTL).setLineSpacing(0f, 1.4f).build()
        }
    }

    /** فاتح ومنوّر من فوق، ولون الصفحة في النص، وأسود تحت الكلام. */
    private fun back(color: Int): Bitmap { return PixelBack.make(resources, w, h, color) }
    private fun oldBack(color: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        val hsv = FloatArray(3).also { Color.colorToHSV(color, it) }
        fun tone(turn: Float, s: Float, v: Float) =
            Color.HSVToColor(floatArrayOf((hsv[0] + turn + 360) % 360, s, v))
        p.shader = LinearGradient(0f, 0f, 0f, h,
            intArrayOf(tone(0f, .80f, 1f), color, tone(0f, .90f, .46f), tone(0f, .9f, .08f), Color.BLACK),
            floatArrayOf(0f, .24f, .48f, .66f, .76f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        // ركن دافي على الشمال، ونور أبيض على اليمين
        fun glow(x: Float, y: Float, r: Float, tint: Int, a: Float) {
            p.shader = RadialGradient(x, y, r, alpha(tint, a), alpha(tint, 0f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p)
        }
        glow(0f, 0f, w * .9f, tone(45f, .7f, 1f), .85f)
        glow(w * .95f, h * .1f, w * .8f, mix(color, .2f), .95f)
        return bmp
    }

    private fun go(n: Int) {
        val next = n.coerceIn(0, pages.size - 1)
        if (next == i) return
        prev = current; old = i; i = next; progress = 0f; changed = now; art.scatter(12f); describe(); invalidate()
    }

    private fun setDone(value: Boolean) { prev = current; old = i; done = value; progress = 0f; changed = now; art.scatter(12f); describe(); invalidate() }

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
        }
        val step = (time - last).coerceIn(0, 40) / 16.67f
        last = time
        val age = (time - born) / 1000f
        val page = pages[i]
        bottom = (rootWindowInsets?.systemWindowInsetBottom ?: 0) / d
        c.drawColor(Color.BLACK)
        c.save(); c.scale(d, d)

        val barY = h - bottom - 54
        // من تحت لفوق: الزرار، الكروت، الوصف، العنوان. والرسمة تاخد الباقي كله
        val list = rows(current)
        val cardsH = if (list == null) 0f else list.size * 48f - 8
        val descH = if (showsNotes(current)) 0f else layouts[current].second.height + 14f
        val extra = cardsH + descH
        lift = if (lift == 0f) extra else lift + (extra - lift) * (1 - .8f.pow(step))
        val descTop = barY - 50 - lift
        val titleY = descTop - 24
        val brandY = titleY - 54
        val right = w - 42

        // الخلفية: تنور بعد ما الاسم يقرب يوصل
        val light = smooth((age - 1.25f) / 1.3f)
        val cross = smooth((time - changed) / 600f)
        if (cross < 1 && old != i) { image.alpha = (light * 255).toInt(); c.drawBitmap(backs[old], null, screen, image) }
        image.alpha = (light * (if (old != i) cross else 1f) * 255).toInt()
        c.drawBitmap(backs[i], null, screen, image)

        // الرسمة من تحت زرار "تخطي" بمسافة مريحة لحد قبل BY HIM بشوية
        val artTop = max((rootWindowInsets?.systemWindowInsetTop ?: 0) / d, 28f) + 68
        val artEnd = max(brandY - 36, artTop + 1)
        // الشكل مربع ومتوسّط المساحة من غير مطّ
        val artW = w - 24
        val artH = artEnd - artTop
        artBottom = artEnd
        art.version = installed
        art.draw(c, current, pages[min(current, pages.size - 1)].color, time, step, w / 2,
            artTop + (artEnd - artTop) * .5f, artW, artH,
            if (changed == 0L) age - 1.35f else max(0f, (time - changed - PixelScene.TRANSITION) / 1000f), smooth((age - 1.35f) / .6f), finger)
        // فيد أسود: الرسمة فوق، والكلام كله على أسود
        val tintTop = art.floorY - 8
        paint.style = Paint.Style.FILL; paint.color = Color.BLACK
        if (tintFade == null || tintFadeTop != tintTop) {
            tintFadeTop = tintTop
            tintFade = LinearGradient(0f, tintTop, 0f, tintTop + 56, intArrayOf(0, 0xD0000000.toInt(), Color.BLACK),
                floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        }
        paint.shader = tintFade
        paint.alpha = (light * 255).toInt()
        c.drawRect(0f, tintTop, w, h, paint)
        // وفيد خفيف فوق علشان الساعة وزرار تخطي يبانوا
        paint.shader = topFade
        c.drawRect(0f, 0f, w, 96f, paint)
        paint.shader = null

        val since = if (changed == 0L) age - 1.55f else (time - changed) / 1000f
        val size = (w * .086f).coerceIn(26f, 34f) - 1f
        fun bar(top: Float, end: Float, a: Float) {
            if (end - top < 1f || a <= 0f) return
            val tint = themeColor(current)
            paint.shader = null; paint.color = alpha(tint, a * .25f)
            c.drawRoundRect(w - 29.5f, top, w - 21.5f, end, 4f, 4f, paint)
            paint.color = Color.BLACK
            paint.shader = LinearGradient(0f, top, 0f, end, intArrayOf(alpha(tint, a * .4f), alpha(Color.WHITE, a), alpha(tint, a * .4f)), null, Shader.TileMode.CLAMP)
            c.drawRoundRect(w - 27, top, w - 24, end, 1.5f, 1.5f, paint)
            paint.shader = null
        }

        // BY HIM: يبدأ في النص وبعدين يروح على محاذاة العنوان
        semi.textSize = 40f; semi.shader = null; semi.textAlign = Paint.Align.LEFT
        val word = "BY HIM"
        val gap = 40 * .24f
        val widths = letters ?: FloatArray(word.length) { semi.measureText(word, it, it + 1) + gap }.also { letters = it }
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
        val target = descTop + lift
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
        val reading = (context.getSystemService(Context.ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager).isTouchExplorationEnabled
        val ready = if (changed == 0L) age > 1.35f else time - changed > PixelScene.TRANSITION
        if (!done && !held && !art.busy && !reading && ready && i < pages.size - 1) {
            progress = min(1f, progress + step / 60f / art.duration(i))
            if (progress >= 1 && i < pages.size - 1) go(i + 1)
        }
        // الأنيميشن بيتكرر طول ما الصفحة ظاهرة، ويقف لوحده لما التطبيق يتغطى
        if (isShown && hasWindowFocus()) postInvalidateOnAnimation()
    }

    private fun title(c: Canvas, n: Int, y: Float, right: Float, size: Float, since: Float, dir: Float, leaving: Boolean) {
        val color = themeColor(n)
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
        val show = !showsNotes(n)
        rows(n)?.let { cards(c, it, pages[min(n, pages.size - 1)].color, if (show) top + layout.height + 14 else top, since, dir, leaving) }
        if (!show) return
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
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 1f; paint.color = alpha(color, .45f * a)
            c.drawRoundRect(24f, y, right, y + 40, 20f, 20f, paint); paint.style = Paint.Style.FILL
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
            val r = button.apply { set(edge - pw, y - ph / 2, edge, y + ph / 2) }
            paint.shader = null
            paint.color = alpha(Color.WHITE, enter * (if (k == i) .08f else .25f))
            c.drawRoundRect(r, ph / 2, ph / 2, paint)
            if (k == i) {
                c.save(); c.clipRect(r.right - r.width() * (if (i == pages.size - 1) checkFill() else progress), r.top, r.right, r.bottom)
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
        val r = button.apply { set(24f, barY - 26, w - 24, barY + 26) }
        paint.shader = null; paint.color = alpha(themeColor(pages.size), .4f * a)
        c.drawRoundRect(r, 26f, 26f, paint)
        c.save(); c.clipRect(r.right - r.width() * (if (checking) checkFill() else 1f), r.top, r.right, r.bottom)
        paint.color = alpha(themeColor(pages.size), .85f * a); c.drawRoundRect(r, 26f, 26f, paint); c.restore()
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

    /** بيحترم إعداد الاهتزاز في الموبايل. */
    private fun buzz() { performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY) }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (born == 0L || now - born < 1700) return true
        touched = now; invalidate()
        val x = e.x / d; val y = e.y / d
        val controls = h - (rootWindowInsets?.systemWindowInsetBottom ?: 0) / d - 92
        when (e.action) {
            MotionEvent.ACTION_DOWN -> { ripX = x; ripY = y; if (y > controls && y < controls + 66) ripAt = SystemClock.uptimeMillis(); downX = x; downY = y; downAt = e.eventTime; travel = 0f; moveX = x; moveY = y; held = true; if (y < artBottom && !skip.contains(x, y)) { finger = PointF(x, y); buzz(); buzzAt = e.eventTime } }
            MotionEvent.ACTION_MOVE -> if (finger != null) {
                travel += hypot(x - moveX, y - moveY); moveX = x; moveY = y
                finger = PointF(x, y)
                // اهتزاز خفيف متكرر طول ما الصباع بيزق البيكسلات
                if (e.eventTime - buzzAt > 70) { buzzAt = e.eventTime; performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }
            }
            MotionEvent.ACTION_CANCEL -> { held = false; finger = null }
            MotionEvent.ACTION_UP -> {
                held = false; finger = null
                val dx = x - downX; val dy = y - downY
                val tap = abs(dx) < 10 && abs(dy) < 10
                if (done) {
                    if (tap && downY > controls) { buzz(); check() }
                    return true
                }
                if (tap && i < pages.size - 1 && skip.contains(downX, downY)) { buzz(); setDone(true) }
                else if (abs(dx) > 40 && abs(dx) > abs(dy) && travel < abs(dx) * 1.6f) go(i + if (dx > 0) 1 else -1)
                else if (tap && downY > controls) {
                    buzz()
                    if (i < pages.size - 1) go(i + 1) else check()
                } else if (tap && downY >= artBottom && e.eventTime - downAt < 300) go(i + if (x < w / 2) 1 else -1)
            }
        }
        return true
    }
}
