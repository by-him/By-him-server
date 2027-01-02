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

    private fun keyboard(h: Int) {
        if (paddingBottom == h) return
        setPadding(0, 0, 0, h)
        body.findViewWithTag<View>("art")?.visibility = if (h > 0) GONE else VISIBLE
    }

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

    private fun clear() { keyboardOff(); body.removeAllViews(); body.setPadding(dp(24), dp(48), dp(24), dp(28)) }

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
    private val values = Array(4) { "" }
    private var current = -1

    private fun valid(i: Int, v: String) = when (i) {
        0 -> v.trim().split(Regex("\\s+")).let { p -> p.size >= 3 && p.all { it.length >= 2 && it.all(Char::isLetter) } }
        else -> v.matches(Regex("01[0125]\\d{8}")) && (i != 2 || v != values[1])
    }

    private fun open(i: Int) {
        current = i; busy = false
        systemUiVisibility = SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        clear()
        bg.calm(); bg.tone(0)
        val bar = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        bar.addView(icon(BACK, Color.WHITE, INK) { back() }.apply { elevation = 2 * d }, LinearLayout.LayoutParams(dp(40), dp(40)))
        for (k in 0..4) bar.addView(View(context).apply { background = shape(if (k <= i) INK else 0xFFDCDCE2.toInt(), r = 3) },
            LinearLayout.LayoutParams(0, dp(5), 1f).apply { marginStart = dp(6) })
        body.put(bar, 0)
        body.put(label(if (i < 4) "خطوة ${i + 1} من 4" else "آخر خطوة", 13f, 0xFF1470F0.toInt(), true), 28)
        body.put(label(titles[i], 30f, INK, true), 6)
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
                body.addView(Hold(context), LinearLayout.LayoutParams(-1, dp(62)).apply { topMargin = dp(20) })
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
            if (i > 0) filters = arrayOf(android.text.InputFilter.LengthFilter(11))
        }
        val note = label("", 13f, GREY)
        val art = Hero(context, i)
        val chips = LinearLayout(context)
        val next = button("التالي", Color.WHITE, fg = INK) { }
        fun update(typed: Boolean) {
            val v = input.text.toString()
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
            if (i == 0) {
                val parts = v.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(3)
                while (chips.childCount > parts.size) chips.removeViewAt(chips.childCount - 1)
                parts.forEachIndexed { k, word ->
                    val chip = chips.getChildAt(k) as TextView? ?: label("", 14f, Color.WHITE, true).also {
                        it.background = shape(INK, r = 20); it.setPadding(dp(16), dp(8), dp(16), dp(8))
                        chips.addView(it, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
                        it.scaleX = .4f; it.scaleY = .4f
                        it.animate().scaleX(1f).scaleY(1f).setDuration(380)
                            .setInterpolator(android.view.animation.OvershootInterpolator(3f)).start()
                    }
                    chip.text = word
                }
            } else {
                val company = mapOf("010" to ("فودافون" to 0xFFE60000), "011" to ("اتصالات" to 0xFF6A9A1F),
                    "012" to ("أورنج" to 0xFFFF7900), "015" to ("WE" to 0xFF5C2D91))[v.take(3)]
                if (company == null) chips.removeAllViews() else if (chips.childCount == 0 || (chips.getChildAt(0) as TextView).text != company.first) {
                    chips.removeAllViews()
                    chips.addView(label(company.first, 14f, Color.WHITE, true).apply {
                        background = shape(company.second.toInt(), r = 20); setPadding(dp(16), dp(8), dp(16), dp(8))
                        alpha = 0f; translationY = 12 * d; animate().alpha(1f).translationY(0f).setDuration(350).start()
                    })
                }
            }
            art.hit(typed)
            note.setTextColor(if (ok) 0xFF16A34A.toInt() else GREY)
            next.setTextColor(if (ok) INK else GREY)
            next.animate().alpha(if (ok) 1f else .85f).scaleX(if (ok) 1f else .97f).setDuration(260).start()
            input.background = frame(when { ok -> 0xFF17C964.toInt(); i > 0 && v.length == 11 -> 0xFFFF3B53.toInt(); else -> INK })
            bg.feel(fill.coerceIn(0f, 1f), ok, i > 0 && v.length == 11 && !ok)
            if (typed) bg.kick(fill, false)
        }
        fun go() {
            val v = input.text.toString().trim()
            if (busy) return
            if (!valid(i, v)) {
                bg.feel(1f, false, true)
                postDelayed({ if (current == i) update(false) }, 700)
                input.animate().translationX(12 * d).setDuration(300)
                    .setInterpolator(android.view.animation.CycleInterpolator(3f)).withEndAction { input.translationX = 0f }.start()
                return
            }
            busy = true; values[i] = v; keyboardOff()
            postDelayed({ if (current == i) open(i + 1) }, 250)
        }
        next.setOnClickListener { Buzz.tap(context); go() }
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
        body.put(chips, 8)
        body.space()
        art.tag = "art"
        art.visibility = if (paddingBottom > 0) GONE else VISIBLE
        body.addView(art, LinearLayout.LayoutParams(-1, dp(170)))
        body.space()
        body.put(next, 20)
        update(false)
        postDelayed({
            if (current == i && input.isAttachedToWindow) {
                input.requestFocus()
                (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(input, 0)
            }
        }, 500)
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
            spin.visibility = GONE; Buzz.done(context); bg.feel(0f, true, false)
            val done = Mark(context, CHECK, Color.WHITE)
            body.addView(done, body.indexOfChild(status), LinearLayout.LayoutParams(dp(112), dp(112)).apply { gravity = Gravity.CENTER_HORIZONTAL })
            status.text = "أهلًا يا ${values[0].substringBefore(' ')}\nحسابك جاهز"
            done.visibility = GONE
            status.text = "أهلًا يا ${values[0].substringBefore(' ')}"
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(22), dp(24), dp(22))
                background = shape(0xFF23232E.toInt(), 0xFF0B0B10.toInt(), r = 28); elevation = 18 * d
            }
            card.put(label("BY HIM  •  كارت الطالب", 12f, 0xFF7FE7FF.toInt(), true), 0)
            card.put(label(values[0], 24f, Color.WHITE, true), 34)
            card.put(label(values[3], 14f, 0xFFB9B9C6.toInt()), 4)
            card.put(label("ولي الأمر  ${values[2]}", 13f, 0xFFB9B9C6.toInt()), 24)
            body.addView(card, body.indexOfChild(status) + 1, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(28) })
            card.cameraDistance = 9000 * d; card.rotationY = -90f; card.alpha = 0f
            card.animate().rotationY(0f).alpha(1f).setStartDelay(200).setDuration(900).setInterpolator(EASE).start()
            addView(Confetti(context), LayoutParams(-1, -1))
            body.put(button("ابدأ مذاكرتك", Color.WHITE, fg = INK) { onClose() }, 0)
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

    /** رسمة الخطوة: أيقونة عايمة وحواليها موجات بتطلع مع كل حرف. */
    private inner class Hero(context: Context, private val step: Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
        private var last = 0L
        fun hit(typed: Boolean) { if (typed) last = android.os.SystemClock.uptimeMillis(); invalidate() }

        override fun onDraw(c: Canvas) {
            val now = android.os.SystemClock.uptimeMillis()
            val x = width / 2f
            val y = height / 2f + kotlin.math.sin(now / 600.0).toFloat() * 5 * d
            val wave = ((now - last) / 700f).coerceIn(0f, 1f)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 2 * d; paint.color = colors[step]
            for (k in 0..1) {
                paint.alpha = (150 * (1f - wave) / (k + 1)).toInt()
                c.drawCircle(x, y, (46 + wave * 34 + k * 14) * d, paint)
            }
            paint.style = Paint.Style.FILL; paint.color = Color.WHITE
            c.drawCircle(x, y, 46 * d, paint)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 4 * d; paint.color = colors[step]
            c.save(); c.translate(x, y); c.scale(d, d); paint.strokeWidth = 4f
            when (step) {
                0 -> { c.drawCircle(0f, -9f, 10f, paint); c.drawArc(-18f, 6f, 18f, 40f, 180f, 180f, false, paint) }
                1 -> { c.drawRoundRect(-13f, -22f, 13f, 22f, 6f, 6f, paint); c.drawLine(-4f, 15f, 4f, 15f, paint) }
                else -> {
                    c.drawCircle(-9f, -8f, 8f, paint); c.drawCircle(12f, -3f, 6f, paint)
                    c.drawArc(-23f, 5f, 5f, 35f, 180f, 180f, false, paint); c.drawArc(2f, 8f, 22f, 30f, 180f, 180f, false, paint)
                }
            }
            c.restore()
            postInvalidateOnAnimation()
        }
    }

    /** اضغط واستنى لحد ما الزرار يتملى. */
    private inner class Hold(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = resources.readex(700) }
        private var fill = 0f
        private var run: ValueAnimator? = null
        init { minimumHeight = dp(62); elevation = 0f }

        private fun to(end: Float, time: Long) {
            run?.cancel()
            run = ValueAnimator.ofFloat(fill, end).apply {
                duration = time
                addUpdateListener {
                    fill = it.animatedValue as Float; invalidate()
                    if (fill >= 1f) { Buzz.done(context); setup() }
                }
                start()
            }
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { parent.requestDisallowInterceptTouchEvent(true); Buzz.light(context); to(1f, (1100 * (1 - fill)).toLong()) }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (fill < 1f) to(0f, 250)
            }
            return true
        }

        override fun performClick(): Boolean { setup(); return true }

        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val h = height.toFloat(); val r = h / 2
            paint.color = Color.WHITE; c.drawRoundRect(0f, 0f, w, h, r, r, paint)
            c.save(); c.clipRect(w * (1 - fill), 0f, w, h)
            paint.color = INK; c.drawRoundRect(0f, 0f, w, h, r, r, paint); c.restore()
            paint.textSize = 17 * d; paint.color = if (fill > .5f) Color.WHITE else INK
            c.drawText(if (fill > 0f) "خليك ضاغط…" else "اضغط مطوّلًا للتأكيد", w / 2, h / 2 + 6 * d, paint)
        }
    }

    private inner class Confetti(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val born = android.os.SystemClock.uptimeMillis()
        private val bits = List(90) { FloatArray(4) { Math.random().toFloat() } }

        override fun onDraw(c: Canvas) {
            val t = (android.os.SystemClock.uptimeMillis() - born) / 1000f
            if (t > 3f) return
            for ((i, b) in bits.withIndex()) {
                val x = b[0] * width + kotlin.math.sin(t * 4 + b[2] * 6) * 18 * d
                val y = -b[1] * height * .6f + t * height * (.45f + b[3] * .35f)
                paint.color = if (i % 5 == 4) Color.WHITE else colors[i % 4]
                paint.alpha = (255 * (3f - t).coerceIn(0f, 1f)).toInt()
                c.save(); c.rotate(t * 300 * (b[2] - .5f), x, y)
                c.drawRoundRect(x - 4 * d, y - 6 * d, x + 4 * d, y + 6 * d, 2 * d, 2 * d, paint)
                c.restore()
            }
            postInvalidateOnAnimation()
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

        private fun about(c: Canvas, i: Int, alpha: Float) {
            val y = height * .3f + 180 * d
            val text = listOf("شرح كل درس وترجعله في أي وقت", "امتحن نفسك واعرف مستواك",
                "درجاتك وتقدمك قدامك أول بأول", "أي سؤال يقف معاك، JIN يرد")[i]
            paint.textSize = 14 * d
            val half = paint.measureText(text) / 2 + 18 * d
            paint.color = Color.BLACK; paint.alpha = (70 * alpha).toInt()
            c.drawRoundRect(width / 2f - half, y - 24 * d, width / 2f + half, y + 14 * d, 19 * d, 19 * d, paint)
            paint.color = Color.WHITE; paint.alpha = (255 * alpha).toInt()
            c.drawText(text, width / 2f, y, paint)
            for (k in 0..3) {
                val x = width / 2f + (1.5f - k) * 16 * d
                val wide = if (k == i) 10 * d else 3 * d
                paint.alpha = if (k == i) 255 else 110
                c.drawRoundRect(x - wide / 2 - d, y + 30 * d, x + wide / 2 + d, y + 35 * d, 3 * d, 3 * d, paint)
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
            if (spinning) {
                words(c)
                val time = (android.os.SystemClock.uptimeMillis() - since) / 2000f
                val part = time - time.toInt()
                about(c, time.toInt() % 4, (kotlin.math.min(part / .15f, (.75f - part) / .15f)).coerceIn(0f, 1f))
                postInvalidateOnAnimation()
            }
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
