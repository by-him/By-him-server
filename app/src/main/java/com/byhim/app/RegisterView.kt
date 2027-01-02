package com.byhim.app

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.*

/** التسجيل: المميزات والنور تحت ← شيت الدخول ← النور يملى ويطلع فوق ← 4 خطوات ← تجهيز الحساب. */
class RegisterView(context: Context) : FrameLayout(context) {
    var onClose: () -> Unit = {}
    private val d = resources.displayMetrics.density
    private val INK = 0xFF141419.toInt()
    private val GREY = 0xFF9A9AA3.toInt()
    private val names = listOf("محاضرات", "امتحانات", "نتايجك", "اسأل JIN")
    private val colors = intArrayOf(0xFF17B8F0.toInt(), 0xFFFF9427.toInt(), 0xFF22C58B.toInt(), 0xFF8B3DF5.toInt())
    private val bg = Back(context)
    private val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private var busy = false

    init {
        isClickable = true; layoutDirection = LAYOUT_DIRECTION_RTL
        setBackgroundColor(0xFFF7F7F9.toInt())
        addView(bg, LayoutParams(-1, -1))
        addView(ScrollView(context).apply { isFillViewport = true; isVerticalScrollBarEnabled = false; addView(body) }, LayoutParams(-1, -1))
        alpha = 0f; animate().alpha(1f).setDuration(450).start()
        postDelayed({ welcome() }, 500)
    }

    private fun keyboard(h: Int) { if (paddingBottom != h) setPadding(0, 0, 0, h) }

    private val watch = ViewTreeObserver.OnGlobalLayoutListener {
        if (android.os.Build.VERSION.SDK_INT < 30) {
            val seen = Rect(); getWindowVisibleDisplayFrame(seen)
            val at = IntArray(2); getLocationOnScreen(at)
            val hidden = at[1] + height - seen.bottom
            keyboard(if (hidden > 150 * d) hidden else 0)
        }
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        if (android.os.Build.VERSION.SDK_INT >= 30) keyboard(insets.getInsets(WindowInsets.Type.ime()).bottom)
        return super.onApplyWindowInsets(insets)
    }

    override fun onDetachedFromWindow() { viewTreeObserver.removeOnGlobalLayoutListener(watch); super.onDetachedFromWindow() }

    private fun dp(v: Int) = (v * d).toInt()
    private fun shape(vararg c: Int, r: Int = 30) =
        GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT, if (c.size == 1) intArrayOf(c[0], c[0]) else c)
            .apply { cornerRadius = r * d }

    private fun label(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        text = t; textSize = size; setTextColor(color)
        typeface = context.resources.readex(if (bold) 700 else 400)
        textAlignment = TEXT_ALIGNMENT_VIEW_START
    }

    private fun button(t: String, vararg c: Int, fg: Int = Color.WHITE, tap: (TextView) -> Unit) =
        label(t, 16f, fg, true).apply {
            background = shape(*c, r = 30); gravity = Gravity.CENTER; textAlignment = TEXT_ALIGNMENT_CENTER
            minHeight = dp(58); isClickable = true; isFocusable = true; letterSpacing = 0f; press()
            setOnClickListener { Buzz.tap(context); tap(this) }
        }

    private fun field(hintText: String, type: Int) = EditText(context).apply {
        hint = hintText; inputType = type; textSize = 15f; setTextColor(INK); setHintTextColor(GREY)
        background = shape(0xFFECECF1.toInt(), r = 16); setPadding(dp(18), dp(16), dp(18), dp(16))
    }

    private fun LinearLayout.put(v: View, top: Int = 12) =
        addView(v, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) })

    private fun LinearLayout.space() = addView(View(context), LinearLayout.LayoutParams(1, 0, 1f))

    private fun keyboardOff() =
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(windowToken, 0)

    private fun clear(hide: Boolean = true) { if (hide) keyboardOff(); body.removeAllViews(); body.setPadding(dp(24), dp(48), dp(24), dp(28)) }

    private fun rise() {
        for (i in 0 until body.childCount) body.getChildAt(i).apply {
            val end = alpha
            alpha = 0f; translationY = 36 * d; scaleX = .96f; scaleY = .96f
            animate().alpha(end).translationY(0f).scaleX(1f).scaleY(1f).setStartDelay(i * 55L).setDuration(640)
                .setInterpolator(EASE).start()
        }
    }

    // ---------- المميزات: الكلام بيلف والنور فوق ----------
    private fun welcome() {
        busy = false
        systemUiVisibility = 0
        clear()
        bg.wheel(true)
        bg.move(TOP, 0, 900)
        body.space()
        body.put(label("مذاكرتك كلها في مكان واحد", 25f, INK, true).apply { textAlignment = TEXT_ALIGNMENT_CENTER }, 0)
        body.put(label("محاضرات، امتحانات، نتايجك، ومعاك JIN", 14f, GREY).apply { textAlignment = TEXT_ALIGNMENT_CENTER }, 8)
        body.put(button("إنشاء حساب", INK) { start() }, 28)
        body.put(button("", Color.WHITE, fg = INK) { start() }.apply {
            text = android.text.SpannableString("المتابعة بجوجل  G").apply {
                setSpan(android.text.style.ForegroundColorSpan(0xFF4285F4.toInt()), length - 1, length, 0)
            }
            background = shape(Color.WHITE, r = 30).apply { setStroke(dp(1), 0xFFDADAE0.toInt()) }
        }, 12)
        rise()
    }

    private fun start() { if (!busy) { busy = true; flood() } }

    // ---------- النور ينزل من فوق لتحت ----------
    private fun flood() {
        bg.wheel(false)
        body.animate().alpha(0f).setDuration(250).withEndAction {
            clear()
            bg.move(FULL, 0, 600)
            postDelayed({ bg.move(DOWN, 0, 1100) }, 650)
            postDelayed({ body.alpha = 1f; open(0) }, 1250)
        }.start()
    }

    // ---------- الخطوات ----------
    private val titles = listOf("اسمك إيه؟", "رقم موبايلك", "رقم ولي الأمر", "إنت في سنة كام؟", "راجع بياناتك")
    private val hints = listOf("الاسم الثلاثي زي ما هو في المدرسة", "هنستخدمه في دخولك على حسابك",
        "علشان نطمّنه على مستواك", "هنجهّزلك محتوى سنتك", "لو في حاجة غلط دوس عليها")
    private val names2 = listOf("الاسم", "موبايلك", "ولي الأمر", "السنة")
    private var current = -1

    private fun valid(i: Int, v: String) = when (i) {
        0 -> v.trim().split(Regex("\\s+")).let { p -> p.size >= 3 && p.all { it.length >= 2 && it.all(Char::isLetter) } }
        else -> v.matches(Regex("01[0125]\\d{8}")) && (i != 2 || v != values[1])
    }

    private fun open(i: Int) {
        current = i; busy = false
        systemUiVisibility = SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        clear(i > 2)
        bg.calm(); bg.tone(0)
        val bar = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        bar.addView(icon(BACK, Color.WHITE, INK) { back() }.apply { elevation = 2 * d }, LinearLayout.LayoutParams(dp(40), dp(40)))
        for (k in 0..4) bar.addView(segment(k, i), LinearLayout.LayoutParams(0, dp(5), 1f).apply { marginStart = dp(6) })
        body.put(bar, 0)
        body.put(label(titles[i], 30f, INK, true), 34)
        body.put(label(hints[i], 14f, GREY), 6)
        when (i) {
            3 -> {
                for (g in listOf("أولى ثانوي", "تانية ثانوي", "تالتة ثانوي")) {
                    val on = values[3] == g
                    body.put(button(g, if (on) INK else Color.WHITE, fg = if (on) Color.WHITE else INK) { b ->
                        if (busy) return@button
                        busy = true; values[3] = g; b.background = shape(INK, r = 20); b.setTextColor(Color.WHITE)
                        bg.kick(1f, true)
                        postDelayed({ if (current == 3) open(4) }, 450)
                    }.apply { background = shape(if (on) INK else Color.WHITE, r = 20); elevation = 3 * d; minHeight = dp(64) }, 14)
                }
                body.space()
            }
            4 -> {
                for (k in 0..3) body.put(label("${names2[k]}\n${values[k]}", 16f, INK, true).apply {
                    background = shape(Color.WHITE, r = 18); elevation = 2 * d
                    setPadding(dp(18), dp(12), dp(18), dp(12)); setOnClickListener { open(k) }
                }, 10)
                body.space()
                body.put(button("تأكيد وإنشاء الحساب", Color.WHITE, fg = INK) { setup() }, 20)
            }
            else -> typing(i)
        }
        rise()
    }

    private fun typing(i: Int) {
        val input = field(if (i == 0) "مثال: أحمد محمد علي" else "01xxxxxxxxx",
            if (i == 0) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS else InputType.TYPE_CLASS_PHONE).apply {
            textSize = 21f; typeface = resources.readex(600); background = frame(0xFFE6E6EC.toInt())
            setPadding(dp(20), dp(20), dp(20), dp(20)); isSingleLine = true
            if (i > 0) filters = arrayOf(android.text.InputFilter.LengthFilter(16))
        }
        val note = label("", 13f, GREY)
        val next = button("التالي", Color.WHITE, fg = INK) { }
        fun update(typed: Boolean) {
            val v = clean(i, input.text.toString())
            val ok = valid(i, v)
            val fill = if (i == 0) v.trim().split(Regex("\\s+")).count { it.length >= 2 } / 3f else v.length / 11f
            note.text = when {
                ok -> "تمام، كمّل"
                i == 2 && v.length == 11 && v == values[1] -> "لازم يكون رقم غير رقمك"
                i > 0 && v.length == 11 -> "الرقم مش صحيح"
                i > 0 && v.isNotEmpty() -> "${v.length} من 11"
                i == 0 && v.isNotBlank() -> "اكتب اسمك الثلاثي"
                else -> ""
            }
            note.setTextColor(if (ok) 0xFF16A34A.toInt() else GREY)
            next.setTextColor(if (ok) INK else GREY)
            next.animate().alpha(if (ok) 1f else .85f).scaleX(if (ok) 1f else .97f).setDuration(260).start()
            input.background = frame(when { ok -> 0xFF17C964.toInt(); i > 0 && v.length == 11 -> 0xFFFF3B53.toInt(); else -> INK })
            bg.feel(fill.coerceIn(0f, 1f), ok, i > 0 && v.length == 11 && !ok)
            if (typed) bg.kick(fill, false)
            if (typed && ok && i > 0) {
                val seen = input.text.toString()
                input.postDelayed({ if (current == i && input.text.toString() == seen) input.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT) }, 650)
            }
        }
        fun go() {
            val v = clean(i, input.text.toString())
            if (busy) return
            if (!valid(i, v)) {
                bg.feel(1f, false, true)
                postDelayed({ if (current == i) update(false) }, 700)
                input.animate().translationX(12 * d).setDuration(300)
                    .setInterpolator(android.view.animation.CycleInterpolator(3f)).withEndAction { input.translationX = 0f }.start()
                return
            }
            busy = true; values[i] = v; Buzz.light(context)
            leave { if (current == i) open(i + 1) }
        }
        next.setOnClickListener { Buzz.tap(context); go() }
        if (i < 2) input.setAutofillHints(if (i == 0) "personName" else View.AUTOFILL_HINT_PHONE)
        input.setText(values[i]); input.setSelection(input.text.length)
        input.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_NEXT
        input.setOnEditorActionListener { _, _, _ -> go(); true }
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(t: android.text.Editable?) = update(true)
        })
        body.put(label(if (i == 0) "الاسم بالكامل" else "رقم الموبايل", 12f, INK, true), 30)
        body.put(input, 8)
        body.put(note, 10)
        body.space()
        body.put(next, 20)
        update(false)
        postDelayed({
            if (current == i && input.isAttachedToWindow) {
                input.requestFocus()
                (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(input, 0)
            }
        }, 60)
    }

    private fun segment(k: Int, i: Int) = View(context).apply {
        val clip = android.graphics.drawable.ClipDrawable(shape(INK, r = 3), Gravity.RIGHT, android.graphics.drawable.ClipDrawable.HORIZONTAL)
        background = android.graphics.drawable.LayerDrawable(arrayOf(shape(0xFFDCDCE2.toInt(), r = 3), clip))
        clip.level = if (k < i) 10000 else 0
        if (k == i) ValueAnimator.ofInt(0, 10000).apply {
            duration = 700; startDelay = 150; interpolator = EASE
            addUpdateListener { clip.level = it.animatedValue as Int }
            start()
        }
    }

    private fun leave(then: () -> Unit) {
        body.animate().alpha(0f).translationX(48 * d).setStartDelay(0).setDuration(190).withEndAction {
            body.alpha = 1f; body.translationX = 0f; then()
        }.start()
    }

    private fun clean(i: Int, raw: String): String {
        if (i == 0) return raw.trim().replace(Regex("\\s+"), " ")
        val digits = raw.mapNotNull { Character.digit(it, 10).takeIf { n -> n >= 0 } }.joinToString("")
        return if (digits.startsWith("201")) "0" + digits.substring(2) else if (digits.startsWith("00201")) "0" + digits.substring(4) else digits
    }

    private fun back() {
        keyboardOff()
        if (current > 0) open(current - 1) else { current = -1; welcome() }
    }

    private fun setup() {
        if (busy) return
        busy = true; current = 5
        systemUiVisibility = 0
        clear()
        bg.calm(); bg.move(FULL, 0, 1200)
        body.space()
        val spin = Mark(context, SPIN, Color.WHITE)
        body.addView(spin, LinearLayout.LayoutParams(dp(72), dp(72)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        val status = label("بنجهّز حسابك…", 24f, Color.WHITE, true).apply { textAlignment = TEXT_ALIGNMENT_CENTER }
        body.put(status, 20)
        body.space()
        postDelayed({
            spin.visibility = GONE; val first = values[0].substringBefore(' '); values.fill(""); Buzz.done(context); bg.feel(0f, true, false)
            val done = Mark(context, CHECK, Color.WHITE)
            body.addView(done, body.indexOfChild(status), LinearLayout.LayoutParams(dp(112), dp(112)).apply { gravity = Gravity.CENTER_HORIZONTAL })
            status.text = "أهلًا يا $first\nحسابك جاهز"
            body.put(button("ابدأ", Color.WHITE, fg = INK) { onClose() }, 0)
        }, 2400)
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e)
        if (e.action == KeyEvent.ACTION_UP) { if (current in 0..4) back() else onClose() }
        return true
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); isFocusableInTouchMode = true; requestFocus()
        viewTreeObserver.addOnGlobalLayoutListener(watch); requestApplyInsets() }

    private companion object {
        val values = Array(4) { "" }
        const val CLOSE = 0
        const val BACK = 1
        const val CHECK = 2
        const val SPIN = 3
        val EASE = android.view.animation.PathInterpolator(.16f, 1f, .3f, 1f)
        val TOP = floatArrayOf(-.4f, -.2f, .45f, .74f, 0f)
        val FULL = floatArrayOf(-.4f, -.2f, 1.1f, 1.4f, 0f)
        val DOWN = floatArrayOf(.64f, 1f, 1.2f, 1.4f, 1f)
    }

    private fun frame(line: Int) = shape(Color.WHITE, r = 22).apply { setStroke(dp(2), line) }

    private fun View.press() = setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> v.animate().scaleX(.96f).scaleY(.96f).setStartDelay(0).setDuration(90).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                v.animate().scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(android.view.animation.OvershootInterpolator(3f)).start()
        }
        false
    }

    private fun icon(kind: Int, fill: Int, fg: Int, tap: () -> Unit) = Mark(context, kind, fg).apply {
        background = shape(fill, r = 40); isClickable = true; press()
        setOnClickListener { Buzz.light(context); tap() }
    }

    /** أيقونات مرسومة: قفل، رجوع، علامة صح بتترسم، ودايرة تحميل. */
    private inner class Mark(context: Context, private var kind: Int, private val ink: Int) : View(context) {
        private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        private var born = android.os.SystemClock.uptimeMillis()
        fun play(next: Int) { kind = next; born = android.os.SystemClock.uptimeMillis(); invalidate() }

        override fun onDraw(c: Canvas) {
            val w = width.toFloat()
            val t = (android.os.SystemClock.uptimeMillis() - born)
            pen.color = ink; pen.strokeWidth = w * .065f
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) = c.drawLine(x1 * w, y1 * w, x2 * w, y2 * w, pen)
            when (kind) {
                CLOSE -> { line(.35f, .35f, .65f, .65f); line(.65f, .35f, .35f, .65f) }
                BACK -> { line(.32f, .5f, .68f, .5f); line(.68f, .5f, .54f, .36f); line(.68f, .5f, .54f, .64f) }
                SPIN -> {
                    val turn = (t % 900) * .4f
                    c.drawArc(w * .1f, w * .1f, w * .9f, w * .9f, turn, 100f + 80f * kotlin.math.sin(t / 300f), false, pen)
                    postInvalidateOnAnimation()
                }
                else -> {
                    val f = (t / 700f).coerceIn(0f, 1f)
                    c.drawArc(w * .06f, w * .06f, w * .94f, w * .94f, -90f, 360f * f, false, pen)
                    val tick = Path().apply { moveTo(w * .3f, w * .52f); lineTo(w * .44f, w * .66f); lineTo(w * .71f, w * .37f) }
                    val m = PathMeasure(tick, false)
                    val part = Path()
                    m.getSegment(0f, m.length * ((t - 350) / 450f).coerceIn(0f, 1f), part, true)
                    if (t > 350) c.drawPath(part, pen)
                    if (t < 800) postInvalidateOnAnimation()
                }
            }
        }
    }

    // ---------- النور ----------
    private inner class Back(context: Context) : View(context) {
        private val light = intArrayOf(0xFF14D6F7.toInt(), 0xFFFFBE0B.toInt(), 0xFFFF6FA8.toInt(), 0xFF9D4BFF.toInt())
        private val deep = intArrayOf(0xFF0A63F0.toInt(), 0xFFFF7A1A.toInt(), 0xFFE5286F.toInt(), 0xFF6A0FE0.toInt())
        private val shaper = ArgbEvaluator()
        // حدود النور: بداية الظهور، أول اللون، آخره، نهاية التلاشي، قلب التدرج
        private var at = floatArrayOf(1f, 1.2f, 1.4f, 1.5f, 1f)
        private var a = light[0]
        private var b = deep[0]
        private var moving: ValueAnimator? = null
        private var toning: ValueAnimator? = null
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var spinning = false
        private var since = 0L

        fun wheel(on: Boolean) { spinning = on; since = android.os.SystemClock.uptimeMillis(); invalidate() }

        fun move(to: FloatArray, delay: Long, time: Long) {
            val from = at.clone()
            moving?.cancel()
            moving = ValueAnimator.ofFloat(0f, 1f).apply {
                startDelay = delay; duration = time; interpolator = android.view.animation.PathInterpolator(.6f, 0f, .2f, 1f)
                addUpdateListener { v -> val f = v.animatedValue as Float; at = FloatArray(5) { from[it] + (to[it] - from[it]) * f }; invalidate() }
                start()
            }
        }

        private var target = 0
        fun tone(i: Int) {
            if (i == target) return
            target = i
            val fromA = a; val fromB = b
            val toA = if (i < 0) 0xFFF7F7F9.toInt() else light[i]
            val toB = if (i < 0) 0xFFF7F7F9.toInt() else deep[i]
            toning?.cancel()
            toning = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 800
                addUpdateListener {
                    val f = it.animatedValue as Float
                    a = shaper.evaluate(f, fromA, toA) as Int; b = shaper.evaluate(f, fromB, toB) as Int; invalidate()
                }
                start()
            }
        }

        /** المميزات بتلف فوق بنعومة ولون الهالة ماشي معاها. */
        private fun words(c: Canvas) {
            val time = (android.os.SystemClock.uptimeMillis() - since) / 2000f
            val n = time.toInt()
            val move = ((time - n - .55f) / .45f).coerceIn(0f, 1f)
            val f = move * move * move * (move * (move * 6 - 15) + 10)
            tone((if (move > 0f) n + 1 else n) % 4)
            paint.typeface = context.resources.readex(700); paint.textAlign = Paint.Align.CENTER
            val mid = width / 2f
            for (k in 0..2) {
                val off = k - f
                val near = (1f - kotlin.math.abs(off)).coerceIn(0f, 1f)
                val alpha = (255 * (1f - .7f * kotlin.math.abs(off)).coerceIn(0f, 1f)).toInt()
                if (alpha == 0) continue
                val item = Math.floorMod(n + k, 4)
                val y = height * .3f + off * 62 * d
                paint.color = Color.WHITE; paint.alpha = alpha
                paint.textSize = (24 + 18 * near) * d
                c.drawText(names[item], mid, y + paint.textSize * .34f, paint)
                if (near > 0f) { // أيقونة الميزة الحالية فوقها
                    val a = (255 * near).toInt()
                    val top = height * .3f - 176 * d
                    paint.color = Color.WHITE; paint.alpha = a
                    c.drawRoundRect(mid - 34 * d, top, mid + 34 * d, top + 68 * d, 22 * d, 22 * d, paint)
                    c.save(); c.translate(mid - 18 * d, top + 16 * d); c.scale(1.5f * d, 1.5f * d)
                    glyph(c, paint, item, colors[item], a)
                    c.restore()
                }
            }
        }

        private var lift = 0f
        private var wantLift = 0f
        private var pulse = 0f
        private var good = 0f
        private var bad = 0f
        private var isGood = false
        private var isBad = false
        private val sparks = mutableListOf<FloatArray>() // x, y, سرعة, عمر

        fun feel(fill: Float, ok: Boolean, wrong: Boolean) { wantLift = fill; isGood = ok; isBad = wrong; invalidate() }
        fun calm() = feel(0f, false, false)

        fun kick(fill: Float, burst: Boolean) {
            pulse = 1f
            val x = width * (1f - (.1f + .8f * fill.coerceIn(0f, 1f)))
            repeat(if (burst) 18 else 3) {
                val spread = if (burst) width * .8f else 90 * d
                sparks.add(floatArrayOf((if (burst) width / 2f else x) + (Math.random().toFloat() - .5f) * spread,
                    height.toFloat(), (3f + Math.random().toFloat() * 5f) * d, 1f))
            }
            invalidate()
        }

        private fun react(c: Canvas) {
            lift += (wantLift - lift) * .08f
            good += ((if (isGood) 1f else 0f) - good) * .08f
            bad += ((if (isBad) 1f else 0f) - bad) * .12f
            pulse *= .9f
            for ((tint, k) in listOf(0xFF17C964.toInt() to good, 0xFFFF3B53.toInt() to bad)) {
                if (k < .01f) continue
                paint.shader = LinearGradient(0f, height * (.62f - .1f * lift), 0f, height.toFloat(),
                    tint and 0xFFFFFF, tint, Shader.TileMode.CLAMP)
                paint.alpha = (255 * k).toInt()
                c.drawRect(0f, height * .4f, width.toFloat(), height.toFloat(), paint)
            }
            val it = sparks.iterator()
            paint.shader = null; paint.color = Color.WHITE
            while (it.hasNext()) {
                val p = it.next()
                p[1] -= p[2]; p[3] -= .018f
                if (p[3] <= 0f) { it.remove(); continue }
                paint.alpha = (230 * p[3]).toInt()
                c.drawCircle(p[0], p[1], 3.5f * d * p[3], paint)
            }
            if (sparks.isNotEmpty() || pulse > .01f || kotlin.math.abs(wantLift - lift) > .005f ||
                kotlin.math.abs((if (isGood) 1f else 0f) - good) > .01f ||
                kotlin.math.abs((if (isBad) 1f else 0f) - bad) > .01f) postInvalidateOnAnimation()
        }

        override fun onDraw(c: Canvas) {
            c.drawColor(0xFFF7F7F9.toInt())
            val (start, top, to, end, flip) = at
            val up = (lift * .16f + pulse * .05f) * flip
            val s = start - up
            val from = top - up
            val first = shaper.evaluate(flip, b, a) as Int
            val second = shaper.evaluate(flip, a, b) as Int
            val len = end - s
            paint.alpha = 255
            paint.shader = LinearGradient(0f, s * height, 0f, end * height,
                intArrayOf(first and 0xFFFFFF, first, second, second and 0xFFFFFF),
                floatArrayOf(0f, (from - s) / len, (to - s) / len, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            paint.shader = null
            if (flip > .5f) react(c)
            if (spinning) { words(c); postInvalidateOnAnimation() }
        }
    }

    private fun glyph(c: Canvas, paint: Paint, i: Int, color: Int, alpha: Int) {
        paint.color = color; paint.alpha = alpha
        fun path(vararg p: Float) = Path().apply {
            moveTo(p[0], p[1])
            for (j in 2 until p.size step 2) lineTo(p[j], p[j + 1])
            close()
        }
        when (i) {
            0 -> c.drawPath(path(6f, 3f, 21f, 12f, 6f, 21f), paint)
            1 -> c.drawPath(path(3f, 21f, 5f, 15f, 16f, 4f, 20f, 8f, 9f, 19f), paint)
            2 -> for (j in 0..2) c.drawRoundRect(3f + j * 7, 15f - j * 6, 7f + j * 7, 21f, 1.5f, 1.5f, paint)
            else -> c.drawPath(path(12f, 1f, 15f, 9f, 23f, 12f, 15f, 15f, 12f, 23f, 9f, 15f, 1f, 12f, 9f, 9f), paint)
        }
    }
}
