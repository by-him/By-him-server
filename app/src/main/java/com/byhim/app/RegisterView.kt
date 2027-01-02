@file:Suppress("DEPRECATION")
package com.byhim.app

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.*
import android.view.animation.PathInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*

/** التسجيل. كل العناصر بتتبني مرة واحدة ومابتتشالش، فمفيش قفزات ولا رعشة. */
class RegisterView(context: Context) : FrameLayout(context) {
    var onClose: () -> Unit = {}
    private val d = resources.displayMetrics.density
    private val INK = 0xFF141419.toInt()
    private val GREY = 0xFF8E8E98.toInt()
    private val BG = 0xFFFBFBFC.toInt()
    private val BLUE get() = intArrayOf(0xFF1FA8F5.toInt(), 0xFFFF9A2E.toInt(), 0xFF9B5CF6.toInt())[step.coerceIn(0, 2)]
    private val GREEN = 0xFF1FC77E.toInt()
    private val RED = 0xFFFF4D63.toInt()
    private val ease = PathInterpolator(.2f, .8f, .2f, 1f)

    private var step = -1
    private var moving = false
    private var kb = 0
    private var editing = false

    private val light = Light(context)
    private val wheel = Wheel(context)
    private val intro = column()
    private val form = FrameLayout(context)
    private val content = column()
    private val progress = LinearLayout(context)
    private val title = text(30f, INK, 700)
    private val hint = text(14f, GREY)
    private val input = EditText(context)
    private val note = text(13f, GREY)
    private val choices = column()
    private val action = button("التالي", INK, Color.WHITE)

    init {
        isClickable = true; layoutDirection = LAYOUT_DIRECTION_RTL; setBackgroundColor(BG); clipChildren = false
        addView(light, LayoutParams(-1, -1))
        buildIntro()
        buildForm()
        alpha = 0f; animate().alpha(1f).setDuration(350).start()
    }

    private fun dp(v: Int) = (v * d).toInt()
    private fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private fun text(size: Float, color: Int, weight: Int = 400, t: String = "") = TextView(context).apply {
        text = t; textSize = size; setTextColor(color); typeface = resources.readex(weight)
        textAlignment = TEXT_ALIGNMENT_VIEW_START
    }
    private fun round(fill: Int, r: Int = 30, line: Int = 0) = GradientDrawable().apply {
        setColor(fill); cornerRadius = r * d; if (line != 0) setStroke(dp(1), line)
    }
    private fun button(t: String, fill: Int, fg: Int, line: Int = 0) = text(16f, fg, 700, t).apply {
        gravity = Gravity.CENTER; textAlignment = TEXT_ALIGNMENT_CENTER
        background = round(fill, 30, line); isClickable = true; isFocusable = true
        setOnTouchListener { v, e ->
            if (e.actionMasked == MotionEvent.ACTION_DOWN) v.animate().scaleX(.97f).scaleY(.97f).setDuration(80).start()
            if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL)
                v.animate().scaleX(1f).scaleY(1f).setDuration(180).start()
            false
        }
    }
    private fun LinearLayout.put(v: View, top: Int, height: Int = -2) =
        addView(v, LinearLayout.LayoutParams(-1, if (height > 0) dp(height) else height).apply { topMargin = dp(top) })

    private fun buildIntro() {
        intro.setPadding(dp(24), 0, dp(24), dp(28))
        intro.addView(wheel, LinearLayout.LayoutParams(-1, 0, 1f))
        intro.put(button("إنشاء حساب", INK, Color.WHITE).apply { setOnClickListener { Buzz.tap(context); go(0) } }, 24, 50)
        intro.put(button("المتابعة بجوجل", Color.WHITE, INK, 0xFFDADAE0.toInt()).apply { setOnClickListener { Buzz.tap(context); go(0) } }, 10, 50)
        for (k in 1 until intro.childCount) intro.getChildAt(k).apply {
            alpha = 0f; translationY = 40 * d
            animate().alpha(1f).translationY(0f).setStartDelay(150L + k * 90L).setDuration(450).setInterpolator(ease).start()
        }
        addView(intro, LayoutParams(-1, -1))
    }

    private fun buildForm() {
        content.setPadding(dp(28), dp(44), dp(28), 0)
        val bar = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        fun chip(t: String, click: () -> Unit) = button(t, 0xCCFFFFFF.toInt(), INK).apply {
            textSize = 13f; setOnClickListener { Buzz.light(context); click() }
        }
        bar.addView(chip("رجوع") { back() }, LinearLayout.LayoutParams(dp(68), dp(34)))
        bar.addView(text(13f, GREY, 600, "حسابك في BY HIM").apply { textAlignment = TEXT_ALIGNMENT_CENTER }, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(chip("✕") { onClose() }, LinearLayout.LayoutParams(dp(34), dp(34)))
        content.put(bar, 0)
        for (k in 0..3) progress.addView(View(context), LinearLayout.LayoutParams(0, dp(6), 1f).apply { marginEnd = dp(6) })
        content.put(progress, 22)
        content.put(title, 14)
        content.put(hint, 4)
        input.apply {
            textSize = 17f; typeface = resources.readex(600); setTextColor(INK); setHintTextColor(0xFFBDBDC6.toInt())
            setPadding(dp(20), 0, dp(20), 0); isSingleLine = true; imeOptions = EditorInfo.IME_ACTION_NEXT
            setOnEditorActionListener { _, _, _ -> next(); true }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { if (!moving && step in 0..2) check() }
            })
        }
        content.put(input, 18, 58)
        content.put(note, 10)
        content.put(choices, 6)
        form.addView(content, LayoutParams(-1, -2))
        action.setOnClickListener { Buzz.light(context); next() }
        form.addView(action, LayoutParams(-1, dp(56), Gravity.BOTTOM).apply { setMargins(dp(28), 0, dp(28), dp(24)) })
        form.visibility = GONE
        addView(form, LayoutParams(-1, -1))
    }

    /** انتقال واحد: اختفاء، تبديل، ظهور. ومفيش ضغطة تانية تتقبل لحد ما يخلص. */
    private fun go(to: Int) {
        if (moving) return
        moving = true
        val opening = step < 0
        val out = if (opening) intro else content
        if (opening) light.place(1f) // اللون يبدأ ينزل مع أول لمسة
        out.animate().alpha(0f).translationY(if (opening) 60 * d else 0f).setDuration(if (opening) 280L else 140L).withEndAction {
            step = to
            fill()
            val shown = if (to < 0) intro else content
            if (opening && to >= 0) {
                // أول دخول: البيانات بتنزل ورا بعض من فوق
                content.alpha = 1f; content.translationY = 0f
                for (k in 0 until content.childCount) content.getChildAt(k).apply {
                    alpha = 0f; translationY = -28 * d
                    animate().alpha(1f).translationY(0f).setStartDelay(100L + k * 45L).setDuration(320).setInterpolator(ease)
                        .withEndAction { animate().setStartDelay(0) }.start()
                }
                content.postDelayed({ moving = false }, 500)
            } else {
                shown.alpha = 0f; shown.translationY = 14 * d
                shown.animate().alpha(1f).translationY(0f).setDuration(280).setInterpolator(ease)
                    .withEndAction { moving = false }.start()
            }
        }.start()
    }

    private fun fill() {
        intro.visibility = if (step < 0) VISIBLE else GONE
        form.visibility = if (step < 0) GONE else VISIBLE
        systemUiVisibility = if (step < 0) 0 else SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        wheel.run(step < 0)
        if (step < 0) { keyboard(false); light.place(0f); return }
        light.place(1f)
        if (step == 4 || step < 0) editing = false
        val accent = if (step == 5) GREEN else BLUE
        progress.visibility = if (step == 5) GONE else VISIBLE
        for (k in 0..3) progress.getChildAt(k).apply {
            background = round(if (k <= step) accent else 0xFFE4E4EA.toInt(), 3)
            if (k == step) { alpha = .2f; animate().alpha(1f).setDuration(600).start() } else alpha = 1f
        }
        title.paint.shader = LinearGradient(resources.displayMetrics.widthPixels - 56 * d, 0f, 80 * d, 0f,
            accent, if (step == 5) 0xFF0A8FE0.toInt() else 0xFF7C3AED.toInt(), Shader.TileMode.CLAMP)
        action.background = GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT,
            intArrayOf(accent, if (step == 5) 0xFF0FA968.toInt() else 0xFF7C3AED.toInt())).apply { cornerRadius = 28 * d }
        title.text = listOf("اسمك", "رقم موبايلك", "رقم ولي الأمر", "إنت في سنة كام؟", "راجع بياناتك", "أهلًا يا ${values[0].substringBefore(' ')}")[step]
        hint.text = listOf("الاسم الثلاثي زي ما هو في المدرسة", "هنستخدمه في دخولك على حسابك", "علشان نطمّنه على مستواك",
            "هنجهّزلك محتوى سنتك", "دوس على أي سطر علشان تعدّله", "حسابك جاهز")[step]
        val typing = step <= 2
        input.visibility = if (typing) VISIBLE else GONE
        note.visibility = input.visibility
        action.visibility = if (step == 3) GONE else VISIBLE
        action.text = when (step) { 4 -> "تأكيد"; 5 -> "ابدأ"; else -> "التالي" }
        action.alpha = 1f
        choices.removeAllViews()
        if (typing) {
            input.inputType = if (step == 0) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS else InputType.TYPE_CLASS_PHONE
            input.hint = if (step == 0) "مثال: أحمد محمد علي" else "01xxxxxxxxx"
            input.typeface = resources.readex(600)
            input.setText(values[step]); input.setSelection(input.text.length)
            check()
            keyboard(true)
            return
        }
        keyboard(false)
        if (step == 3) for (g in listOf("أولى ثانوي", "تانية ثانوي", "تالتة ثانوي")) {
            val on = values[3] == g
            choices.put(button(g, if (on) INK else 0xFFF0F0F4.toInt(), if (on) Color.WHITE else INK).apply {
                setOnClickListener { Buzz.light(context); values[3] = g; go(4) }
                translationX = -40 * d; alpha = 0f
                animate().translationX(0f).alpha(1f).setStartDelay(150L + choices.childCount * 80L).setDuration(350).setInterpolator(ease)
                    .withEndAction { animate().setStartDelay(0) }.start()
            }, 10, 58)
        }
        if (step == 4) listOf("الاسم", "موبايلك", "ولي الأمر", "السنة").forEachIndexed { k, name ->
            choices.put(text(16f, INK, 600, "$name  ✎\n${values[k]}").apply {
                background = round(0xFFF0F0F4.toInt(), 14); setPadding(dp(18), dp(14), dp(18), dp(14))
                setOnClickListener { editing = true; go(k) }
            }, 10)
        }
        light.tone(if (step == 5) GREEN else 0xFF9B5CF6.toInt(), if (step == 5) .9f else .3f)
        if (step == 5) Buzz.done(context)
    }

    private fun clean(raw: String): String {
        if (step == 0) return raw.trim().replace(Regex("\\s+"), " ")
        val n = raw.mapNotNull { c -> Character.digit(c, 10).takeIf { it >= 0 } }.joinToString("")
        return if (n.startsWith("201")) "0" + n.drop(2) else if (n.startsWith("00201")) "0" + n.drop(4) else n
    }

    private fun problem(v: String): String? = when {
        step == 0 && v.split(" ").count { it.length > 1 } < 3 -> "اكتب اسمك الثلاثي"
        step > 0 && !v.matches(Regex("01[0125]\\d{8}")) -> "رقم موبايل من 11 رقم"
        step == 2 && v == values[1] -> "لازم يكون غير رقمك"
        else -> null
    }

    private fun frame(color: Int) { input.background = round(Color.WHITE, 20).apply { setStroke(dp(2), if (color != INK) color else 0xFFE4E4EA.toInt()) } }

    private fun shake() {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 380
            addUpdateListener { val f = it.animatedValue as Float; input.translationX = kotlin.math.sin(f * 6 * Math.PI).toFloat() * 10 * d * (1f - f) }
            start()
        }
    }

    private fun check() {
        val v = clean(input.text.toString())
        values[step] = v
        val ok = problem(v) == null
        val part = if (step == 0) v.split(" ").count { it.length > 1 } / 3f else v.length / 11f
        val wrong = !ok && step > 0 && v.length >= 11
        note.setTextColor(if (ok) GREEN else if (wrong) RED else GREY)
        note.text = if (ok) "تمام" else if (v.isEmpty()) " " else problem(v)
        frame(if (ok) GREEN else if (wrong) RED else INK)
        action.alpha = if (ok) 1f else .35f
        light.tone(if (ok) GREEN else if (wrong) RED else BLUE, .25f + .55f * part.coerceIn(0f, 1f))
    }

    private fun next() {
        if (moving) return
        when (step) {
            in 0..2 -> {
                val error = problem(values[step])
                if (error == null) go(if (editing && !(step == 1 && values[1] == values[2])) 4 else step + 1)
                else { shake(); note.text = error; note.setTextColor(RED); frame(RED); light.tone(RED, .7f) }
            }
            4 -> go(5)
            5 -> { values.fill(""); onClose() }
        }
    }

    private fun back() { if (!moving) { if (step in 0..4) go(step - 1) else onClose() } }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e)
        if (e.action == KeyEvent.ACTION_UP) back()
        return true
    }

    // ---------- الكيبورد: النور والزرار بس بيتحركوا فوقه، من غير إعادة رسم للصفحة ----------
    private fun keyboard(show: Boolean) {
        val m = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        if (show) { input.requestFocus(); m.restartInput(input); m.showSoftInput(input, 0) }
        else { m.hideSoftInputFromWindow(windowToken, 0); requestFocus() }
    }

    private fun lift(h: Int) {
        if (h == kb) return
        kb = h
        for (v in listOf<View>(light, action)) v.animate().translationY(-h.toFloat()).setStartDelay(0).setDuration(220).setInterpolator(ease).start()
    }

    private val watch = ViewTreeObserver.OnGlobalLayoutListener {
        if (android.os.Build.VERSION.SDK_INT < 30) {
            val seen = Rect(); getWindowVisibleDisplayFrame(seen)
            val at = IntArray(2); getLocationOnScreen(at)
            val hidden = at[1] + height - seen.bottom
            lift(if (hidden > 150 * d) hidden else 0)
        }
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        if (android.os.Build.VERSION.SDK_INT >= 30) lift(insets.getInsets(WindowInsets.Type.ime()).bottom)
        return super.onApplyWindowInsets(insets)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow(); isFocusableInTouchMode = true; requestFocus()
        viewTreeObserver.addOnGlobalLayoutListener(watch); requestApplyInsets(); wheel.run(step < 0)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnGlobalLayoutListener(watch); wheel.run(false); super.onDetachedFromWindow()
    }

    /** نور واحد: فوق في المقدمة، وتحت في الخطوات. */
    private inner class Light(context: Context) : View(context) {
        private val paint = Paint()
        private val mix = ArgbEvaluator()
        private var color = 0xFF17B8F0.toInt()
        private var level = .35f
        private var pos = 0f
        private var toning: ValueAnimator? = null
        private var placing: ValueAnimator? = null
        private var goal = 0
        private var target = 0f
        private var goalLevel = -1f

        fun tone(next: Int, strength: Float) {
            if (next == goal && strength == goalLevel) return
            goal = next; goalLevel = strength
            val from = color; val was = level
            toning?.cancel()
            toning = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 420
                addUpdateListener {
                    val f = it.animatedValue as Float
                    color = mix.evaluate(f, from, next) as Int; level = was + (strength - was) * f; invalidate()
                }
                start()
            }
        }

        fun place(to: Float) {
            if (to == target) return
            target = to
            placing?.cancel()
            placing = ValueAnimator.ofFloat(pos, to).apply {
                duration = 900; interpolator = PathInterpolator(.65f, 0f, .25f, 1f)
                addUpdateListener { pos = it.animatedValue as Float; invalidate() }
                start()
            }
        }

        /** موجة لون واحدة: بتبدأ فوق، تتمط وهي نازلة، وتستقر تحت. */
        override fun onDraw(c: Canvas) {
            val h = height.toFloat()
            val cy = h * pos
            val rest = h * (.12f + .26f * level)
            val r = h * .58f * (1f - pos) + rest * pos + h * .22f * kotlin.math.sin(Math.PI * pos).toFloat()
            val clear = color and 0xFFFFFF
            val soft = (0x99 shl 24) or clear
            paint.alpha = (255 * (1f - .25f * pos)).toInt()
            paint.shader = LinearGradient(0f, cy - r, 0f, cy + r, intArrayOf(clear, soft, color, soft, clear),
                floatArrayOf(0f, .25f, .5f, .75f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, cy - r, width.toFloat(), minOf(h, cy + r), paint)
            // تحت الكيبورد: نفس اللون، علشان مايبانش فراغ وهو طالع
            if (pos > .95f) { paint.shader = null; paint.color = color; paint.alpha = (255 * .75f).toInt(); c.drawRect(0f, h, width.toFloat(), h * 2, paint) }
        }

        init { setWillNotDraw(false) }
    }

    /** عناوين كبيرة على اليمين بجريدنت، بتتبدل لوحدها: القديم يطلع والجديد ييجي من تحت. */
    private inner class Wheel(context: Context) : View(context) {
        private val top = listOf("محاضراتك", "امتحاناتك", "نتايجك", "اسأل JIN")
        private val bottom = listOf("في جيبك", "من موبايلك", "قدامك", "في أي وقت")
        private val sub = listOf("ذاكر في الوقت اللي يناسبك", "حل وإنت في مكانك", "تابع مستواك أول بأول", "معاك وإنت بتذاكر")
        private val colors = intArrayOf(0xFF17B8F0.toInt(), 0xFFFF9427.toInt(), 0xFF22C58B.toInt(), 0xFF8B3DF5.toInt())
        private val from = intArrayOf(0xFF0A8FE0.toInt(), 0xFFFF7A1A.toInt(), 0xFF0FA968.toInt(), 0xFF7C3AED.toInt())
        private val to = intArrayOf(0xFF7C3AED.toInt(), 0xFFEC3F8C.toInt(), 0xFF0A8FE0.toInt(), 0xFFEC3F8C.toInt())
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.RIGHT }
        private val bold = resources.readex(700)
        private val plain = resources.readex(400)
        private var since = SystemClock.uptimeMillis()
        private var on = true

        fun run(value: Boolean) {
            if (value && !on) since = SystemClock.uptimeMillis()
            on = value
            if (on) invalidate()
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_UP) {
                val t = (SystemClock.uptimeMillis() - since) / 2800f
                if (t - t.toInt() < .75f) since = SystemClock.uptimeMillis() - ((t.toInt() + .75f) * 2800f).toLong()
                Buzz.light(context)
            }
            return true
        }

        override fun onDraw(c: Canvas) {
            if (!on) return
            val t = (SystemClock.uptimeMillis() - since) / 2800f
            val n = t.toInt()
            val m = ((t - n - .75f) / .25f).coerceIn(0f, 1f)
            val f = m * m * (3 - 2 * m)
            light.tone(colors[(if (m > 0f) n + 1 else n) % 4], .35f)
            slide(c, n % 4, -f * 70 * d, 1f - f)
            if (m > 0f) slide(c, (n + 1) % 4, (1f - f) * 70 * d, f)
            // شرط التقدم
            var x = width.toFloat()
            val y = height * .94f
            paint.shader = null
            for (k in 0..3) {
                val active = k == (if (f > .5f) n + 1 else n) % 4
                val w = (if (active) 28 else 8) * d
                paint.color = if (active) from[k] else 0xFFD8D8E0.toInt()
                c.drawRoundRect(x - w, y, x, y + 6 * d, 3 * d, 3 * d, paint)
                x -= w + 6 * d
            }
            postInvalidateOnAnimation()
        }

        private fun slide(c: Canvas, i: Int, dy: Float, a: Float) {
            val right = width.toFloat()
            val y = height * .64f + dy
            paint.typeface = bold
            paint.textSize = minOf(54 * d, width * .16f)
            paint.color = Color.BLACK; paint.alpha = (255 * a).toInt()
            paint.shader = LinearGradient(right, 0f, right - width * .75f, 0f, from[i], to[i], Shader.TileMode.CLAMP)
            c.drawText(top[i], right, y, paint)
            c.drawText(bottom[i], right, y + paint.textSize * 1.3f, paint)
            val below = y + paint.textSize * 1.3f + 38 * d
            paint.shader = null; paint.typeface = plain; paint.textSize = 16 * d
            paint.color = GREY; paint.alpha = (255 * a).toInt()
            c.drawText(sub[i], right, below, paint)
            icon(c, i, right - 36 * d, height * .22f + dy * .5f, a)
        }

        private fun icon(c: Canvas, i: Int, x: Float, y: Float, a: Float) {
            val size = 36 * d
            paint.color = Color.WHITE; paint.alpha = (255 * a).toInt()
            c.drawRoundRect(x - size, y - size, x + size, y + size, 24 * d, 24 * d, paint)
            paint.color = colors[i]; paint.alpha = (255 * a).toInt()
            fun path(vararg p: Float) = Path().apply {
                moveTo(p[0], p[1]); for (j in 2 until p.size step 2) lineTo(p[j], p[j + 1]); close()
            }
            c.save(); c.translate(x - 22 * d, y - 22 * d); c.scale(1.83f * d, 1.83f * d)
            when (i) {
                0 -> c.drawPath(path(6f, 3f, 21f, 12f, 6f, 21f), paint)
                1 -> c.drawPath(path(3f, 21f, 5f, 15f, 16f, 4f, 20f, 8f, 9f, 19f), paint)
                2 -> for (j in 0..2) c.drawRoundRect(3f + j * 7, 15f - j * 6, 7f + j * 7, 21f, 1.5f, 1.5f, paint)
                else -> c.drawPath(path(12f, 1f, 15f, 9f, 23f, 12f, 15f, 15f, 12f, 23f, 9f, 15f, 1f, 12f, 9f, 9f), paint)
            }
            c.restore()
        }
    }

    private companion object { val values = Array(4) { "" } }
}
