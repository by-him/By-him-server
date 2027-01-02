package com.byhim.app

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.InputType
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.*

/** التسجيل: سواد ← أبيض ← المميزات ← شيت الدخول ← 3 خطوات ← تجهيز الحساب. */
class RegisterView(context: Context) : FrameLayout(context) {
    var onClose: () -> Unit = {}
    private val d = resources.displayMetrics.density
    private val INK = 0xFF141419.toInt()
    private val GREY = 0xFF9A9AA3.toInt()
    private val names = listOf("محاضرات", "امتحانات", "نتايجك", "اسأل JIN")
    private val colors = intArrayOf(0xFF17B8F0.toInt(), 0xFFFF9427.toInt(), 0xFF22C58B.toInt(), 0xFF8B3DF5.toInt())
    private val bg = Back(context)
    private val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private var sheet: View? = null

    init {
        isClickable = true; layoutDirection = LAYOUT_DIRECTION_RTL
        setBackgroundColor(Color.BLACK)
        addView(bg, LayoutParams(-1, -1))
        addView(ScrollView(context).apply { isFillViewport = true; addView(body) }, LayoutParams(-1, -1))
        bg.alpha = 0f; body.alpha = 0f
        welcome()
        bg.animate().alpha(1f).setStartDelay(1000).setDuration(700).start()
        body.animate().alpha(1f).setStartDelay(1500).setDuration(600).start()
    }

    private fun dp(v: Int) = (v * d).toInt()
    private fun shape(vararg c: Int, r: Int = 30) =
        GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT, if (c.size == 1) intArrayOf(c[0], c[0]) else c)
            .apply { cornerRadius = r * d }

    private fun label(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        text = t; textSize = size; setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        textAlignment = TEXT_ALIGNMENT_VIEW_START
    }

    private fun button(t: String, vararg c: Int, fg: Int = Color.WHITE, tap: (TextView) -> Unit) =
        label(t, 16f, fg, true).apply {
            background = shape(*c); gravity = Gravity.CENTER; textAlignment = TEXT_ALIGNMENT_CENTER
            minHeight = dp(56); elevation = 4 * d; isClickable = true; isFocusable = true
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
            alpha = 0f; translationY = 28 * d
            animate().alpha(end).translationY(0f).setStartDelay(i * 60L).setDuration(380)
                .setInterpolator(DecelerateInterpolator()).start()
        }
    }

    // ---------- المميزات ----------
    private fun welcome() {
        clear()
        body.space()
        body.put(label("مذاكرتك،\nبشكل تاني", 30f, Color.WHITE, true))
        body.put(label("محاضرات وامتحانات ونتايج في مكان واحد", 14f, 0xDDFFFFFF.toInt()), 8)
        body.put(button("تسجيل", Color.WHITE, 0xFFE4F4FF.toInt(), fg = INK) { openSheet(false) }, 24)
        body.put(button("G   تسجيل بجوجل", 0xFF5B4BEA.toInt(), 0xFF1746C9.toInt()) { openSheet(true) })
    }

    // ---------- شيت الدخول ----------
    private fun openSheet(google: Boolean) {
        if (sheet != null) return
        val shade = FrameLayout(context).apply { setBackgroundColor(0xB3000000.toInt()); isClickable = true; elevation = 12 * d }
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(20), dp(22), dp(28))
            background = shape(Color.WHITE, r = 30)
        }
        box.put(label(if (google) "الدخول بجوجل" else "تسجيل حساب", 18f, INK, true), 0)
        box.put(label("نسخة تجربة: مفيش حساب بيتعمل دلوقتي", 13f, GREY), 6)
        val mail = field("البريد الإلكتروني", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        val pass = field("كلمة السر", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        if (!google) { box.put(mail, 18); box.put(pass) }
        val spin = ProgressBar(context).apply { visibility = GONE }
        box.addView(spin, LinearLayout.LayoutParams(dp(44), dp(44)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(16) })
        var busy = false
        box.put(button("دخول", 0xFF2E8BFF.toInt(), 0xFF1F5FE0.toInt()) { b ->
            if (busy) return@button
            if (!google && !android.util.Patterns.EMAIL_ADDRESS.matcher(mail.text).matches()) mail.error = "اكتب إيميل صحيح"
            else if (!google && pass.text.length < 6) pass.error = "6 حروف على الأقل"
            else {
                busy = true; keyboardOff(); b.visibility = INVISIBLE; spin.visibility = VISIBLE
                postDelayed({ spin.visibility = GONE; b.visibility = VISIBLE; b.text = "✓  تم" }, 1300)
                postDelayed({ closeSheet { step(0) } }, 2100)
            }
        }, 18)
        shade.addView(box, LayoutParams(-1, -2, Gravity.BOTTOM))
        addView(shade, LayoutParams(-1, -1))
        sheet = shade
        shade.alpha = 0f; shade.animate().alpha(1f).setDuration(250).start()
        box.translationY = 500 * d
        box.animate().translationY(0f).setDuration(420).setInterpolator(DecelerateInterpolator(2f)).start()
    }

    private fun closeSheet(then: () -> Unit = {}) {
        val s = sheet ?: return
        s.animate().alpha(0f).setDuration(260).withEndAction { removeView(s); sheet = null; then() }.start()
    }

    // ---------- الخطوات ----------
    private val titles = listOf("اسمك", "سنتك الدراسية", "رقم ولي الأمر")

    private fun step(i: Int) {
        clear()
        bg.flood(colors[intArrayOf(0, 1, 3)[i]])
        body.put(label("كمّل\nحسابك", 15f, Color.WHITE, true), 0)
        body.space()
        for (k in 0 until i) body.put(label("✓  ${titles[k]}", 14f, GREY), 10)
        body.put(label(titles[i], 26f, INK, true), 20)
        body.put(label(listOf("اكتب اسمك الثلاثي", "اكتب صفك الدراسي", "11 رقم علشان نطمّنه عليك")[i], 14f, GREY), 6)
        val input = field(titles[i], if (i == 2) InputType.TYPE_CLASS_PHONE else InputType.TYPE_CLASS_TEXT)
        body.put(input, 16)
        for (k in i + 1..2) body.put(label("○  ${titles[k]}", 14f, GREY).apply { alpha = .5f }, 12)
        var busy = false
        body.put(button("التالي", INK, INK) { b ->
            if (busy) return@button
            val v = input.text.toString().trim()
            val ok = when (i) {
                0 -> v.split(Regex("\\s+")).size >= 3
                1 -> v.isNotEmpty()
                else -> v.matches(Regex("01[0125]\\d{8}"))
            }
            if (!ok) input.error = "راجع البيانات" else {
                busy = true; keyboardOff(); b.text = "◌  بنحفظ…"
                postDelayed({ if (i < 2) step(i + 1) else setup() }, 900)
            }
        }, 22)
        rise()
    }

    private fun setup() {
        clear()
        bg.white()
        body.space()
        for (t in titles) body.put(label("✓  $t", 15f, GREY), 16)
        val spin = ProgressBar(context)
        body.addView(spin, LinearLayout.LayoutParams(dp(36), dp(36)).apply { topMargin = dp(22) })
        val status = label("بنجهّز حسابك…", 20f, INK, true)
        body.put(status)
        body.space()
        rise()
        postDelayed({
            spin.visibility = GONE; status.text = "✓  حسابك جاهز"; status.setTextColor(0xFF16A34A.toInt()); Buzz.tap(context)
            body.put(button("تمام", INK, INK) { onClose() })
        }, 2600)
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e)
        if (e.action == KeyEvent.ACTION_UP) { if (sheet != null) closeSheet() else onClose() }
        return true
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); isFocusableInTouchMode = true; requestFocus() }

    // ---------- الخلفية: الهالة وعجلة المميزات ----------
    private inner class Back(context: Context) : View(context) {
        private var mode = 0
        private var tint = colors[0]
        private var full = 0f
        private val born = SystemClock.uptimeMillis()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun flood(color: Int) {
            val from = tint
            mode = 1
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1100
                addUpdateListener {
                    val t = it.animatedFraction
                    tint = ArgbEvaluator().evaluate(minOf(1f, t * 2), from, color) as Int
                    full = 1f - t; invalidate()
                }
            }.start()
        }

        fun white() { mode = 2; invalidate() }

        private fun halo(c: Canvas, x: Float, y: Float, r: Float, color: Int, solid: Float) {
            paint.shader = RadialGradient(x, y, r, intArrayOf(color, color, color and 0xFFFFFF),
                floatArrayOf(0f, solid, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(x, y, r, paint); paint.shader = null
        }

        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            c.drawColor(Color.WHITE)
            if (mode == 1) {
                paint.color = Color.BLACK
                paint.shader = LinearGradient(0f, h * .12f, 0f, h * (.5f + .8f * full), tint, Color.WHITE, Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w, h, paint); paint.shader = null
            }
            if (mode != 0) return
            val time = (SystemClock.uptimeMillis() - born - 1500).coerceAtLeast(0L) / 1600f
            val n = time.toInt()
            val move = ((time - n - .7f) / .3f).coerceIn(0f, 1f)
            val f = move * move * (3 - 2 * move)
            val color = ArgbEvaluator().evaluate(f, colors[n % 4], colors[(n + 1) % 4]) as Int
            val breath = 1f + .04f * kotlin.math.sin(time * 3f)
            halo(c, w / 2, h * 1.02f, h * .68f * breath, color, .5f)
            halo(c, w * .7f, h * .22f, w * .6f * breath, (color and 0xFFFFFF) or 0x55000000, 0f)
            for (k in -1..2) {
                val off = k - f
                val alpha = (255 * (1f - .85f * minOf(1f, kotlin.math.abs(off)))).toInt()
                if (k == 2 && f == 0f) continue
                val item = Math.floorMod(n + k, 4)
                val y = h * .22f + off * 56 * d
                paint.color = INK; paint.alpha = alpha; paint.textSize = 30 * d
                paint.typeface = Typeface.DEFAULT_BOLD; paint.textAlign = Paint.Align.RIGHT
                c.drawText(names[item], w - 76 * d, y + 10 * d, paint)
                icon(c, item, w - 46 * d, y, alpha)
            }
            postInvalidateOnAnimation()
        }

        private fun icon(c: Canvas, i: Int, x: Float, y: Float, alpha: Int) {
            paint.color = colors[i]; paint.alpha = alpha
            c.drawRoundRect(x - 18 * d, y - 18 * d, x + 18 * d, y + 18 * d, 11 * d, 11 * d, paint)
            paint.color = Color.WHITE; paint.alpha = alpha
            fun path(vararg p: Float) = Path().apply {
                moveTo(x + p[0] * d, y + p[1] * d)
                for (j in 2 until p.size step 2) lineTo(x + p[j] * d, y + p[j + 1] * d)
                close()
            }
            when (i) {
                0 -> c.drawPath(path(-5f, -8f, 9f, 0f, -5f, 8f), paint)
                1 -> c.drawPath(path(-9f, 9f, -7f, 2f, 4f, -9f, 9f, -4f, -2f, 7f), paint)
                2 -> for (j in 0..2) c.drawRect(x + (-9 + j * 7) * d, y + (3 - j * 6) * d, x + (-5 + j * 7) * d, y + 9 * d, paint)
                else -> c.drawPath(path(0f, -11f, 3f, -3f, 11f, 0f, 3f, 3f, 0f, 11f, -3f, 3f, -11f, 0f, -3f, -3f), paint)
            }
        }
    }
}
