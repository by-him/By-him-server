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

// عدد الشَّرطات بين الحروف: غيّر الأرقام دي علشان تطوّل أو تقصّر
private const val TITLE_STRETCH = 2
private const val TEXT_STRETCH = 0
private const val BUTTON_STRETCH = 3

/** تطويل الكلام العربي (كـــلـــود): الشَّرطة بتتحط بس بين حرفين متوصلين. */
private fun stretch(text: String, count: Int): String {
    val joinsNext = "ئبتثجحخسشصضطظعغفقكلمنهي"
    val joinsPrev = joinsNext + "آأؤإاةدذرزوى"
    val out = StringBuilder()
    for ((k, ch) in text.withIndex()) {
        out.append(ch)
        val next = text.getOrNull(k + 1) ?: continue
        // "لا" حرف واحد، مينفعش يتفصل
        if (ch in joinsNext && next in joinsPrev && !(ch == 'ل' && next in "آأإا")) repeat(count) { out.append('ـ') }
    }
    return out.toString()
}

/** كل الرسم بوحدة dp. التقيل (الخلفيات والأشكال والنص) بيتجهز مرة واحدة. */
class IntroView(context: Context) : View(context) {
    private val d = resources.displayMetrics.density
    private val face = resources.getFont(R.font.handjet)
    private fun textPaint(weight: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face; fontVariationSettings = "'wght' $weight"; textScaleX = 1.1f
    }
    private val regular = textPaint(400); private val semi = textPaint(600); private val bold = textPaint(700)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val art = PixelScene(resources).also { it.onBuzz = { Buzz.light(context) } }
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
    private var downX = 0f; private var downY = 0f; private var downAt = 0L
    private var held = false
    private var buzzAt = 0L
    private var touched = 0L
    private var prev = 0
    private var cardDx = 0f; private var onCard = false
    private var cardTop = 0f; private var cardBottom = 0f
    // كل نقطة وهي بتتحول لزرار: قيمتها وقت ما التنقل بدأ
    private val morphFrom = FloatArray(pages.size)
    private val morph = FloatArray(pages.size)
    private val shape = Path()
    private var descW = 290
    private val slots = Array(pages.size) { RectF() }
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
    private var checkLabel = "ادخل"
    private val spin = object : Runnable {
        override fun run() { if (checking) { art.scatter(10f); invalidate(); postDelayed(this, 700) } }
    }

    var onEnter: () -> Unit = {}
    private var readyAt = 0L
    private val autoEnter = Runnable { if (isShown && (done || i == pages.size - 1)) check() else readyAt = 0L }
    private fun stopAuto() { if (readyAt != 0L) { readyAt = 0L; removeCallbacks(autoEnter) } }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        // التايمر يبدأ من الأول لو صفحة التحديث غطّت المقدمة
        if (visibility != VISIBLE && readyAt != 0L) removeCallbacks(autoEnter)
        readyAt = 0L
    }

    // مؤقتًا: مفيش بحث عن تحديث، الزرار بيتملي وبعدين ندخل
    private fun check() {
        if (checking) return
        checking = true; checkAt = now; answerFrom = 0f; answerAt = now; checkLabel = "بندخل…"; post(spin)
        postDelayed({ checking = false; removeCallbacks(spin); onEnter() }, 1600)
    }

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
        @Suppress("DEPRECATION")
        if (focused) systemUiVisibility = SYSTEM_UI_FLAG_FULLSCREEN or SYSTEM_UI_FLAG_LAYOUT_STABLE or
            SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or SYSTEM_UI_FLAG_IMMERSIVE_STICKY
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
        descW = (w - 57).toInt().coerceAtLeast(1)
        layouts = (0..pages.size).map { n ->
            val body = stretch(if (n == pages.size) "بنجهّزلك الباقي، استنّانا قريب."
                else pages[n].desc, TEXT_STRETCH)
            val tp = textPaint(400).apply {
                textSize = 21f
                this.color = Color.WHITE
                val tint = themeColor(n)
                shader = LinearGradient(descW.toFloat(), 0f, 0f, 56f,
                    intArrayOf(Color.WHITE, mix(tint, .45f), mix(tint, .85f)), null, Shader.TileMode.CLAMP)
            }
            fun make() = StaticLayout.Builder.obtain(body, 0, body.length, tp, descW)
                .setTextDirection(TextDirectionHeuristics.RTL).setLineSpacing(0f, 1.1f).build()
            // سطرين بالكتير: الخط يصغر لحد ما يكفي
            var layout = make()
            while (layout.lineCount > 2 && tp.textSize > 14f) { tp.textSize -= .5f; layout = make() }
            tp to layout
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
        morph.copyInto(morphFrom); prev = current; old = i; i = next; progress = 0f; changed = now; art.scatter(12f); describe(); invalidate()
    }

    private fun setDone(value: Boolean) { morph.copyInto(morphFrom); prev = current; old = i; done = value; progress = 0f; changed = now; art.scatter(12f); describe(); invalidate() }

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
        // زرار الدخول بيتداس لوحده بعد ٥ ثواني
        if ((done || i == pages.size - 1) && !checking) {
            if (readyAt == 0L) { readyAt = time; postDelayed(autoEnter, 5000) }
        } else stopAuto()
        val page = pages[i]
        // الشاشة تفضل منورة لحد ما الانترو تخلص، وبعدها ترجع لمدة الموبايل
        val awake = !done && i < pages.size - 1
        if (keepScreenOn != awake) keepScreenOn = awake
        bottom = (rootWindowInsets?.systemWindowInsetBottom ?: 0) / d
        c.drawColor(Color.BLACK)
        c.save(); c.scale(d, d)

        val barY = h - bottom - 46
        val list = rows(current)
        val cardsH = if (list == null) 0f else list.size * 48f - 8
        val descH = if (showsNotes(current)) 0f else layouts[current].second.height + 14f
        // نفس الارتفاع في كل الصفحات علشان الكلام ميطلعش وينزل
        lift = max(layouts.maxOf { it.second.height } + 14f, max(cardsH + descH, 60f))
        cardBottom = barY - 40
        val descTop = barY - 61 - lift
        val titleY = descTop - 16
        val brandY = titleY - 52
        cardTop = brandY - 24
        val right = w - 43

        // الخلفية: تنور بعد ما الاسم يقرب يوصل
        val light = smooth((age - 1.25f) / 1.3f)
        val cross = smooth((time - changed) / 600f)
        if (cross < 1 && old != i) { image.alpha = (light * 255).toInt(); c.drawBitmap(backs[old], null, screen, image) }
        image.alpha = (light * (if (old != i) cross else 1f) * 255).toInt()
        c.drawBitmap(backs[i], null, screen, image)

        // الرسمة من تحت زرار "تخطي" بمسافة مريحة لحد قبل BY HIM بشوية
        val artTop = max((rootWindowInsets?.systemWindowInsetTop ?: 0) / d, 28f) + 68
        val artEnd = max(cardTop - 8, artTop + 1)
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
        glow(c, w * .85f, h * .72f, w * .7f, pages[i].color, light)
        glow(c, w * .1f, h * .95f, w * .65f, pages[i].color, light)
        val enter = ease((age - 1.5f) / .7f)
        if (!held) cardDx += (0f - cardDx) * (1 - .7f.pow(step))
        accent(c, brandY, titleY - 48, descTop + lift, pages[i].color, enter)

        // BY HIM: يبدأ في النص وبعدين يروح على محاذاة العنوان
        semi.textSize = 32f; semi.shader = null; semi.textAlign = Paint.Align.LEFT
        val word = "BY HIM"
        val gap = 32 * .36f
        val widths = letters ?: FloatArray(word.length) { semi.measureText(word, it, it + 1) + gap }.also { letters = it }
        val total = widths.sum() - gap
        val move = smooth((age - .85f) / .8f)
        val small = .6f
        val scale = 1 + (small - 1) * move
        val from = w / 2 - total * scale / 2
        // جريدنت من الأبيض للون الصفحة
        semi.shader = LinearGradient(0f, 0f, total, 0f, pages[i].color, Color.WHITE, Shader.TileMode.CLAMP)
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
        // النص بيتحرك جوه الكارت: يدخل من الشمال للتالي ومن اليمين للسابق
        val dir = if (current >= prev) 1f else -1f
        c.save(); c.translate(cardDx, 0f); c.clipRect(0f, cardTop, w - 24, barY - 38)
        if (changed != 0L && since < .2f) {
            c.save(); c.translate(dir * 40 * smooth(since / .2f), 0f)
            title(c, prev, titleY, right, since, true)
            body(c, prev, descTop, since, true)
            c.restore()
        }
        val entry = since - if (changed == 0L) .08f else .15f
        val rest = 1 - ease(entry / .55f)
        c.save(); c.translate(-dir * 48 * rest, 0f)
        title(c, current, titleY, right, entry, false)
        body(c, current, descTop, entry - .08f, false)
        c.restore(); c.restore()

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

    private fun title(c: Canvas, n: Int, y: Float, right: Float, since: Float, leaving: Boolean) {
        val t = if (leaving) 1 - smooth(since / .2f) else ease(since / .35f)
        val a = stretch(titleA(n), TITLE_STRETCH) + " "; val b = stretch(titleB(n), TITLE_STRETCH)
        val color = pages[min(n, pages.size - 1)].color
        bold.shader = null; bold.textAlign = Paint.Align.RIGHT; bold.textSize = 48f
        bold.textSize = 48f * min(1f, (right - 24) / bold.measureText(a + b))
        bold.color = alpha(Color.WHITE, t)
        c.drawText(a, right, y, bold)
        bold.color = alpha(color, t)
        bold.setShadowLayer(14f, 0f, 0f, alpha(color, .8f * t))
        c.drawText(b, right - bold.measureText(a), y, bold)
        bold.clearShadowLayer()
    }

    /** شرطة لكل صفحة: الحالية طويلة وبتتملي مع الوقت. */
    private fun accent(c: Canvas, brandY: Float, top: Float, end: Float, color: Int, a: Float) {
        paint.style = Paint.Style.FILL; paint.shader = null
        val left = w - 28; val right = w - 23
        val from = brandY - 14
        val short = 10f; val gap = 5f
        val long = max(short, end - from - (short + gap) * (pages.size - 1))
        var y = from
        for (k in pages.indices) {
            val height = short + (long - short) * morph[k]
            paint.color = alpha(if (k < i) color else Color.WHITE, a * if (k < i) .7f else .2f)
            c.drawRect(left, y, right, y + height, paint)
            if (k == i) {
                paint.color = alpha(color, a)
                c.drawRect(left, y, right, y + height * if (i == pages.size - 1) 1f else progress, paint)
            }
            y += height + gap
        }
    }

    private fun body(c: Canvas, n: Int, top: Float, since: Float, leaving: Boolean) {
        if (showsNotes(n) && now - born < 2200) return // not over the black splash
        val (tp, layout) = layouts[n]
        val show = !showsNotes(n)
        rows(n)?.let { cards(c, it, pages[min(n, pages.size - 1)].color, if (show) top + layout.height + 14 else top, since, 0f, leaving) }
        if (!show) return
        for (k in 0 until layout.lineCount) {
            val t = if (leaving) smooth(since / .2f) else ease((since - k * .09f) / .55f)
            tp.alpha = ((if (leaving) 1 - t else t) * 255).toInt()
            c.save(); c.translate(w - 43 - descW, top)
            c.clipRect(0f, layout.getLineTop(k).toFloat(), descW.toFloat(), layout.getLineBottom(k).toFloat())
            layout.draw(c); c.restore()
        }
    }

    private fun cards(c: Canvas, list: List<Pair<String, String>>, color: Int, top: Float, since: Float, dir: Float, leaving: Boolean) {
        list.forEachIndexed { k, (tag, title) ->
            val t = if (leaving) smooth(since / .2f) else ease((since - k * .09f) / .55f)
            val a = if (leaving) 1 - t else t
            val y = top + dir * (if (leaving) t else 1 - t) * 18 + k * 48
            val right = w - 43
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
            val fit = android.text.TextUtils.ellipsize(title, regular, max(1f, right - 56 - tagW), android.text.TextUtils.TruncateAt.END)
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

    private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int, a: Float) {
        paint.style = Paint.Style.FILL; paint.color = Color.BLACK
        paint.shader = RadialGradient(x, y, r, alpha(color, .75f * a), alpha(color, 0f), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, paint)
        paint.shader = null
    }

    /** مستطيل بأركان بيكسل متدرجة. وهو صغير بيبقى نقطة بيكسل. */
    private fun pixelShape(r: RectF, u: Float): Path = shape.apply {
        rewind()
        moveTo(r.left + 2 * u, r.top); lineTo(r.right - 2 * u, r.top)
        lineTo(r.right - 2 * u, r.top + u); lineTo(r.right - u, r.top + u)
        lineTo(r.right - u, r.top + 2 * u); lineTo(r.right, r.top + 2 * u)
        lineTo(r.right, r.bottom - 2 * u); lineTo(r.right - u, r.bottom - 2 * u)
        lineTo(r.right - u, r.bottom - u); lineTo(r.right - 2 * u, r.bottom - u)
        lineTo(r.right - 2 * u, r.bottom); lineTo(r.left + 2 * u, r.bottom)
        lineTo(r.left + 2 * u, r.bottom - u); lineTo(r.left + u, r.bottom - u)
        lineTo(r.left + u, r.bottom - 2 * u); lineTo(r.left, r.bottom - 2 * u)
        lineTo(r.left, r.top + 2 * u); lineTo(r.left + u, r.top + 2 * u)
        lineTo(r.left + u, r.top + u); lineTo(r.left + 2 * u, r.top + u)
        close()
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    /** النقطة الحالية بتتفرد وتبقى زرار، والقديم يرجع نقطة (من اليمين للشمال). */
    private fun controls(c: Canvas, time: Long, age: Float, step: Float, barY: Float) {
        val enter = ease((age - 1.9f) / .7f)
        val y = barY + (1 - enter) * 24
        val raw = if (changed == 0L) 1f else ((time - changed) / 650f).coerceIn(0f, 1f)
        val t = raw
        val dot = 22f; val gap = 2f
        val wide = min(250f, w - 16 - (dot + gap) * (pages.size - 1))
        var x = w / 2 + (wide + (dot + gap) * (pages.size - 1)) / 2
        val last = i == pages.size - 1
        val color = pages[i].color
        for (k in pages.indices) {
            morph[k] = lerp(morphFrom[k], if (k == i) 1f else 0f, t)
            val width = lerp(dot, wide, morph[k])
            slots[k].set(x - width, y - 31, x, y + 31)
            x -= width + gap
        }
        paint.style = Paint.Style.FILL; paint.shader = null
        for (k in pages.indices) if (k != i) {
            val g = morph[k]
            val side = lerp(10f, 58f, smooth(g / .45f))
            val hw = lerp(side, wide, smooth((g - .45f) / .55f)) / 2; val hh = side / 2
            button.set(slots[k].centerX() - hw, y - hh, slots[k].centerX() + hw, y + hh)
            paint.color = alpha(if (k < i) color else 0xFF55555F.toInt(), enter)
            c.drawPath(pixelShape(button, lerp(2f, 6f, g)), paint)
        }
        val g = morph[i]
        val side = lerp(10f, 58f, smooth(g / .45f))
        val hw = lerp(side, wide, smooth((g - .45f) / .55f)) / 2; val hh = side / 2
        val r = button.apply { set(slots[i].centerX() - hw, y - hh, slots[i].centerX() + hw, y + hh) }
        val u = lerp(2f, 6f, g)
        // ضل بيكسل تحت الزرار
        r.offset(0f, 5f * g)
        paint.color = alpha(Color.rgb(Color.red(color) / 2, Color.green(color) / 2, Color.blue(color) / 2), enter)
        c.drawPath(pixelShape(r, u), paint)
        r.offset(0f, -5f * g)
        pixelShape(r, u)
        paint.color = alpha(0xFF1B1B21.toInt(), enter); c.drawPath(shape, paint)
        // الملء: مكعبات بيكسل بتزحف من اليمين
        val fill = if (last) checkFill() else progress
        c.save(); c.clipPath(shape)
        if (fill > 0f) {
            val front = r.right - r.width() * fill
            paint.color = Color.BLACK; paint.alpha = (enter * 255).toInt()
            paint.shader = LinearGradient(r.right, r.top, r.left, r.bottom, color, mix(color, .65f), Shader.TileMode.CLAMP)
            c.drawRect(front, r.top, r.right, r.bottom, paint)
            val cell = 7f
            var row = 0
            var top = r.top
            while (top < r.bottom) {
                val extra = ((row * 5 + time / 140) % 4).toInt()
                c.drawRect(front - extra * cell, top, front, top + cell, paint)
                if (extra < 2) c.drawRect(front - (extra + 2) * cell, top, front - (extra + 1) * cell, top + cell, paint)
                top += cell; row++
            }
            paint.shader = null
        }
        // لمعة فوق
        paint.color = alpha(Color.WHITE, .16f * enter)
        c.drawRect(r.left, r.top, r.right, r.top + 2 * u, paint)
        c.restore()
        // حدود
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f
        paint.color = alpha(mix(color, .6f), enter * g); c.drawPath(shape, paint)
        paint.style = Paint.Style.FILL
        val show = enter * ((g - .75f) / .25f).coerceIn(0f, 1f)
        if (show > 0f) {
            val label = if (last) checkLabel else stretch("التالي", BUTTON_STRETCH)
            val arrow = if (last) 0f else 32f
            bold.shader = null; bold.textAlign = Paint.Align.CENTER; bold.textSize = 30f
            bold.textSize = 30f * min(1f, max(1f, r.width() - 24 - arrow) / bold.measureText(label))
            val cx = r.centerX() + arrow / 2
            val tip = cx - bold.measureText(label) / 2 - 32 - 3 * sin(time / 220f)
            val front = r.right - r.width() * fill
            fun ink(tint: Int, from: Float, to: Float) {
                c.save(); c.clipRect(from, r.top, to, r.bottom)
                bold.color = alpha(tint, show)
                c.drawText(label, cx, y + bold.textSize * .32f, bold)
                if (!last) {
                    paint.color = alpha(tint, show)
                    fun px(dx: Int, dy: Int) = c.drawRect(tip + dx * 4, y - 2 + dy * 4, tip + dx * 4 + 4, y + 2 + dy * 4, paint)
                    for (k in 0..4) px(k, 0)
                    px(1, -1); px(2, -2); px(1, 1); px(2, 2)
                }
                c.restore()
            }
            ink(Color.WHITE, r.left, front)
            ink(0xFF1B1B21.toInt(), front, r.right)
        }
        ripple(c, r, time)
        glass(c, ease((age - 2.05f) / .7f).takeIf { !last } ?: 0f)
    }

    /** صفحة "في البناء": من غير الزرار ده الطالب بيقف قدام شاشة مفيهاش أي حاجة يعملها. */
    private fun doneButton(c: Canvas, time: Long, barY: Float) {
        val a = ease((time - changed) / 700f)
        val r = button.apply { set(12f, barY - 28, w - 12, barY + 28) }
        paint.shader = null; paint.color = alpha(themeColor(pages.size), .4f * a)
        c.drawRoundRect(r, 26f, 26f, paint)
        c.save(); c.clipRect(r.right - r.width() * (if (checking) checkFill() else 1f), r.top, r.right, r.bottom)
        paint.color = alpha(themeColor(pages.size), .85f * a); c.drawRoundRect(r, 26f, 26f, paint); c.restore()
        semi.textSize = 14f; semi.shader = null; semi.textAlign = Paint.Align.CENTER
        semi.color = alpha(Color.WHITE, a)
        c.drawText(checkLabel, r.centerX(), barY + 5, semi)
        ripple(c, r, time)
    }

    private val skip = RectF()

    /** زر التخطي بنفس شكل بيكسل زر التالي. */
    private fun glass(c: Canvas, a: Float) {
        val top = max((rootWindowInsets?.systemWindowInsetTop ?: 0) / d, 28f) + 8
        skip.set(20f, top, 110f, top + 40)
        if (a <= 0f) return
        val color = pages[i].color
        paint.shader = null; paint.style = Paint.Style.FILL
        paint.color = alpha(0xFF1B1B21.toInt(), .7f * a); c.drawPath(pixelShape(skip, 4f), paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f
        paint.color = alpha(mix(color, .7f), a); c.drawPath(shape, paint)
        paint.style = Paint.Style.FILL
        semi.textSize = 20f; semi.shader = null; semi.textAlign = Paint.Align.CENTER
        semi.color = alpha(Color.WHITE, a)
        c.drawText("تخطي", skip.centerX() + 8, skip.centerY() + 6, semi)
        // سهمين بيكسل
        paint.color = alpha(Color.WHITE, a)
        for (n in 0..1) for (k in -2..2) {
            val px = skip.left + 14 + n * 9 + abs(k) * 3
            c.drawRect(px, skip.centerY() + k * 3 - 1.5f, px + 3, skip.centerY() + k * 3 + 1.5f, paint)
        }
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
    private fun buzz() = Buzz.light(context)

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (born == 0L || now - born < 1700) return true
        touched = now; invalidate()
        val x = e.x / d; val y = e.y / d
        val controls = h - (rootWindowInsets?.systemWindowInsetBottom ?: 0) / d - 86
        when (e.action) {
            MotionEvent.ACTION_DOWN -> {
                ripX = x; ripY = y; if (y > controls) ripAt = SystemClock.uptimeMillis()
                downX = x; downY = y; travel = 0f; moveX = x; moveY = y; held = true
                onCard = !done && y > cardTop && y < controls
                if (y < cardTop && !skip.contains(x, y)) { finger = PointF(x, y); buzz(); buzzAt = e.eventTime }
            }
            MotionEvent.ACTION_MOVE -> if (finger != null && abs(x - downX) > 14 && abs(x - downX) > abs(y - downY)) {
                finger = null; art.cancelTouch()
            } else if (onCard) cardDx = ((x - downX) / 2).coerceIn(-40f, 40f)
            else if (finger != null) {
                travel += hypot(x - moveX, y - moveY); moveX = x; moveY = y
                finger = PointF(x, y)
                // اهتزاز خفيف متكرر طول ما الصباع بيزق البيكسلات
                buzzAt = e.eventTime
            }
            MotionEvent.ACTION_CANCEL -> { held = false; finger = null; onCard = false }
            MotionEvent.ACTION_UP -> {
                val onArt = finger != null
                held = false; finger = null; onCard = false
                val dx = x - downX; val dy = y - downY
                val tap = abs(dx) < 10 && abs(dy) < 10
                if (tap && onArt) art.tap(x, y)
                if (done) {
                    if (tap && downY > controls) { buzz(); check() }
                    return true
                }
                if (tap && i < pages.size - 1 && skip.contains(downX, downY)) { buzz(); setDone(true) }
                else if (abs(dx) > 40 && abs(dx) > abs(dy) && travel < abs(dx) * 1.6f) go(i + if (dx > 0) 1 else -1)
                else if (tap && downY > controls) {
                    buzz()
                    val k = slots.indexOfFirst { x >= it.left - 2 && x <= it.right + 2 }
                    if (k >= 0 && k != i) go(k) else if (k == i) { if (i < pages.size - 1) go(i + 1) else check() }
                }
            }
        }
        return true
    }
}
