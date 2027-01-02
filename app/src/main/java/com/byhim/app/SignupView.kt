@file:Suppress("DEPRECATION")
package com.byhim.app

import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.*
import android.view.animation.PathInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*

/** التسجيل: رسمة المدرسة فوق، ولوحة واحدة تحت فيها سؤال واحد. */
class SignupView(context: Context) : LinearLayout(context) {
    var onClose: () -> Unit = {}
    private val d = resources.displayMetrics.density
    private val INK = 0xFF1E1830.toInt()
    private val SOFT = 0xFF7D7790.toInt()
    private val LINE = 0xFFE7E4EE.toInt()
    private val PAPER = 0xFFFFFBF7.toInt()
    private val ease = PathInterpolator(.2f, .8f, .2f, 1f)
    private val scene = Scene(context)
    private val panel = LinearLayout(context).apply {
        orientation = VERTICAL; setPadding(dp(28), dp(28), dp(28), dp(24))
    }
    private var step = -1
    private val glow = Glow()
    private val values = Array(4) { "" }

    init {
        orientation = VERTICAL; isClickable = true; layoutDirection = LAYOUT_DIRECTION_RTL
        val paper = GradientDrawable().apply {
            setColor(PAPER); val r = 28 * d
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        }
        panel.background = android.graphics.drawable.LayerDrawable(arrayOf(paper, glow))
        panel.setPadding(dp(28), dp(28), dp(28), dp(48))
        setBackgroundColor(PAPER)
        addView(scene, LayoutParams(-1, 0, 1f))
        addView(panel, LayoutParams(-1, -2).apply { topMargin = -dp(28) })
        show(-1)
    }

    private fun dp(v: Int) = (v * d).toInt()
    private fun text(t: String, size: Float, color: Int = INK, weight: Int = 400) = TextView(context).apply {
        text = t; textSize = size; setTextColor(color); typeface = resources.readex(weight)
        textAlignment = TEXT_ALIGNMENT_VIEW_START; setLineSpacing(0f, 1.15f)
    }
    private fun box(fill: Int, line: Int = 0) = GradientDrawable().apply {
        setColor(fill); cornerRadius = 16 * d; if (line != 0) setStroke(dp(1), line)
    }
    private fun button(t: String, filled: Boolean = true, tap: () -> Unit) =
        text(t, 16f, if (filled) PAPER else INK, 600).apply {
            gravity = Gravity.CENTER; textAlignment = TEXT_ALIGNMENT_CENTER
            background = if (filled) box(INK) else box(PAPER, LINE)
            isClickable = true; isFocusable = true
            setOnClickListener { Buzz.light(context); tap() }
        }
    private fun add(v: View, top: Int, height: Int = -2) =
        panel.addView(v, LayoutParams(-1, if (height > 0) dp(height) else height).apply { topMargin = dp(top) })

    private fun keyboard(show: View?) {
        val m = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        if (show == null) m.hideSoftInputFromWindow(windowToken, 0)
        else { show.requestFocus(); m.showSoftInput(show, 0) }
    }

    private fun show(next: Int) {
        val forward = next > step
        step = next
        keyboard(null)
        panel.removeAllViews()
        scene.focus(if (next < 0) 0f else (next + 1) / 5f)
        when {
            next < 0 -> glow.to(0xFF3D7BFF.toInt(), .6f)
            next == 5 -> glow.to(0xFF1FCB7A.toInt(), 1f)
            next == 4 -> glow.to(0xFF8B5CF6.toInt(), .7f)
            else -> glow.to(0xFF3D7BFF.toInt(), .35f)
        }
        when (next) {
            -1 -> {
                add(text("BY HIM", 13f, SOFT, 700).apply { letterSpacing = .3f }, 0)
                add(text("مذاكرتك تبدأ من هنا", 28f, INK, 700), 8)
                add(text("محاضرات وامتحانات ونتايجك في مكان واحد", 14f, SOFT), 6)
                add(button("إنشاء حساب") { show(0) }, 28, 56)
                add(button("المتابعة بجوجل", false) { show(0) }, 10, 56)
            }
            0 -> question("اسمك الثلاثي", "مثال: أحمد محمد علي", InputType.TYPE_CLASS_TEXT)
            1 -> question("رقم موبايلك", "01xxxxxxxxx", InputType.TYPE_CLASS_PHONE)
            2 -> question("رقم ولي الأمر", "01xxxxxxxxx", InputType.TYPE_CLASS_PHONE)
            3 -> {
                header("سنتك الدراسية")
                for (g in listOf("أولى ثانوي", "تانية ثانوي", "تالتة ثانوي"))
                    add(button(g, values[3] == g) { values[3] = g; show(4) }, 10, 56)
            }
            4 -> {
                header("راجع بياناتك")
                val names = listOf("الاسم", "موبايلك", "ولي الأمر", "السنة")
                for (k in 0..3) {
                    val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; setOnClickListener { show(k) } }
                    row.addView(text(names[k], 13f, SOFT), LayoutParams(dp(88), -2))
                    row.addView(text(values[k], 16f, INK, 600), LayoutParams(0, -2, 1f))
                    add(row, 0, 48)
                    add(View(context).apply { setBackgroundColor(LINE) }, 0, 1)
                }
                add(button("تأكيد") { show(5) }, 22, 56)
            }
            else -> {
                Buzz.done(context)
                add(text("أهلًا يا ${values[0].substringBefore(' ')}", 28f, INK, 700), 0)
                add(text("حسابك جاهز", 15f, SOFT), 6)
                add(button("ابدأ") { onClose() }, 28, 56)
            }
        }
        // حركة واحدة بس: اللوحة بتتزحلق في اتجاه الخطوة
        for (i in 0 until panel.childCount) panel.getChildAt(i).apply {
            alpha = 0f; translationX = (if (forward) -32 else 32) * d
            animate().alpha(1f).translationX(0f).setStartDelay(i * 30L).setDuration(420).setInterpolator(ease).start()
        }
    }

    private fun header(title: String) {
        val bar = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        bar.addView(text("رجوع", 14f, SOFT, 600).apply { setPadding(0, dp(8), dp(16), dp(8)); setOnClickListener { back() } }, LayoutParams(0, -2, 1f))
        if (step < 4) bar.addView(text("${step + 1} / 4", 14f, SOFT, 600), LayoutParams(-2, -2))
        add(bar, 0)
        add(text(title, 26f, INK, 700), 8)
    }

    private fun question(title: String, example: String, type: Int) {
        val i = step
        header(title)
        val input = EditText(context).apply {
            hint = example; inputType = type; textSize = 18f; typeface = resources.readex(600)
            setTextColor(INK); setHintTextColor(0xFFB6B1C4.toInt()); background = box(Color.WHITE, LINE)
            setPadding(dp(18), 0, dp(18), 0); isSingleLine = true; imeOptions = EditorInfo.IME_ACTION_NEXT
            if (i > 0) filters = arrayOf(InputFilter.LengthFilter(11))
            setText(values[i]); setSelection(text.length)
        }
        val error = text("", 13f, 0xFFC4314B.toInt())
        fun go() {
            val v = input.text.toString().trim()
            val problem = when {
                i == 0 && v.split(Regex("\\s+")).size < 3 -> "اكتب الاسم ثلاثي"
                i > 0 && !v.matches(Regex("01[0125]\\d{8}")) -> "اكتب رقم موبايل صحيح من 11 رقم"
                i == 2 && v == values[1] -> "رقم ولي الأمر لازم يكون غير رقمك"
                else -> null
            }
            if (problem != null) { glow.to(0xFFFF4560.toInt(), .85f); error.text = problem; input.background = box(Color.WHITE, 0xFFC4314B.toInt()) }
            else { values[i] = v; show(i + 1) }
        }
        input.setOnEditorActionListener { _, _, _ -> go(); true }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                error.text = ""; input.background = box(Color.WHITE, INK); react(i, s.toString())
            }
        })
        if (values[i].isNotEmpty()) react(i, values[i])
        add(input, 18, 58)
        add(error, 6)
        add(button("التالي") { go() }, 8, 56)
        postDelayed({ if (step == i && input.isAttachedToWindow) keyboard(input) }, 450)
    }

    /** النور بيعلى مع الكتابة، ويخضرّ لما الإجابة تبقى صح، ويحمرّ لو الرقم غلط. */
    private fun react(i: Int, raw: String) {
        val v = raw.trim()
        val words = v.split(Regex("\\s+")).count { it.isNotEmpty() }
        val done = if (i == 0) words >= 3 else v.length == 11
        val ok = done && (i == 0 || (v.matches(Regex("01[0125]\\d{8}")) && (i != 2 || v != values[1])))
        val part = (if (i == 0) words / 3f else v.length / 11f).coerceIn(0f, 1f)
        glow.to(if (ok) 0xFF1FCB7A.toInt() else if (done && i > 0) 0xFFFF4560.toInt() else 0xFF3D7BFF.toInt(), .35f + .6f * part)
        glow.beat()
    }

    private fun back() { show(if (step > 0) step - 1 else -1) }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e)
        if (e.action == KeyEvent.ACTION_UP) { if (step in 0..4) back() else onClose() }
        return true
    }

    // الكيبورد: الرسمة هي اللي بتصغر واللوحة بتفضل فوقه
    private fun lift(h: Int) { if (paddingBottom != h) setPadding(0, 0, 0, h) }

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
        viewTreeObserver.addOnGlobalLayoutListener(watch); requestApplyInsets()
    }

    override fun onDetachedFromWindow() { viewTreeObserver.removeOnGlobalLayoutListener(watch); super.onDetachedFromWindow() }

    /** نور من تحت اللوحة: لونه وقوته على حسب الحالة. */
    private inner class Glow : android.graphics.drawable.Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val mix = android.animation.ArgbEvaluator()
        private var color = 0xFF3D7BFF.toInt()
        private var level = 0f
        private var pulse = 0f
        private var change: android.animation.ValueAnimator? = null
        private var tap: android.animation.ValueAnimator? = null

        fun to(next: Int, strength: Float) {
            val from = color; val was = level
            change?.cancel()
            change = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 550; interpolator = ease
                addUpdateListener {
                    val f = it.animatedValue as Float
                    color = mix.evaluate(f, from, next) as Int; level = was + (strength - was) * f; invalidateSelf()
                }
                start()
            }
        }

        fun beat() {
            tap?.cancel()
            tap = android.animation.ValueAnimator.ofFloat(1f, 0f).apply {
                duration = 450
                addUpdateListener { pulse = it.animatedValue as Float; invalidateSelf() }
                start()
            }
        }

        override fun draw(c: Canvas) {
            val w = bounds.width().toFloat(); val h = bounds.height().toFloat()
            val tall = (90f + 190f * level + 22f * pulse) * d
            val clear = color and 0xFFFFFF
            val core = ((110 + 90 * level + 40 * pulse).toInt().coerceAtMost(235) shl 24) or clear
            paint.shader = RadialGradient(0f, 0f, 1f, intArrayOf(core, (core ushr 25 shl 24) or clear, clear),
                floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
            c.save(); c.translate(w / 2, h); c.scale(w * .95f, tall)
            c.drawRect(-1f, -1f, 1f, 0f, paint)
            c.restore()
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(filter: ColorFilter?) {}
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    /** رسمة المدرسة: الكاميرا بتنزل بهدوء من السما للباب مع كل خطوة. */
    private inner class Scene(context: Context) : View(context) {
        private val art = BitmapFactory.decodeResource(resources, R.drawable.school, BitmapFactory.Options().apply { inScaled = false })
        private val paint = Paint().apply { isFilterBitmap = false }
        private val at = RectF()
        private var now = 0f
        private var move: android.animation.ValueAnimator? = null

        fun focus(to: Float) {
            move?.cancel()
            move = android.animation.ValueAnimator.ofFloat(now, to).apply {
                duration = 900; interpolator = ease
                addUpdateListener { now = it.animatedValue as Float; invalidate() }
                start()
            }
        }

        override fun onDraw(c: Canvas) {
            val scale = maxOf(width.toFloat() / art.width, height.toFloat() / art.height) * (1f + .12f * now)
            val w = art.width * scale; val h = art.height * scale
            val x = (width - w) / 2
            val y = (height - h) * (.35f + .5f * now)
            at.set(x, y, x + w, y + h)
            c.drawBitmap(art, null, at, paint)
        }
    }
}
