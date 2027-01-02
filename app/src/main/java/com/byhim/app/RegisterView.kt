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
        bg.alpha = 0f
        alpha = 0f; animate().alpha(1f).setDuration(450).start()
        postDelayed({
            bg.animate().alpha(1f).setDuration(650).start()
            bg.show(0)
        }, 1450)
        postDelayed({ welcome() }, 1850)
    }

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
            background = shape(*c); gravity = Gravity.CENTER; textAlignment = TEXT_ALIGNMENT_CENTER
            minHeight = dp(54); isClickable = true; isFocusable = true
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
        bg.wheel(true)
        body.space()
        body.put(label("مذاكرتك كلها في مكان واحد", 22f, INK, true).apply { textAlignment = TEXT_ALIGNMENT_CENTER }, 0)
        body.put(label("ابدأ دلوقتي في دقيقة", 14f, GREY).apply { textAlignment = TEXT_ALIGNMENT_CENTER }, 6)
        body.put(button("تسجيل", 0xFF26262E.toInt(), 0xFF0B0B0F.toInt()) { openSheet(false) }, 24)
        body.put(button("تسجيل بجوجل", 0xFF17C7F5.toInt(), 0xFF1456E8.toInt()) { openSheet(true) })
        rise()
    }

    // ---------- شيت الدخول ----------
    private fun google(tap: () -> Unit) = button("", 0xFFFFFFFF.toInt(), fg = INK) { tap() }.apply {
        text = android.text.SpannableString("المتابعة بجوجل  G").apply {
            setSpan(android.text.style.ForegroundColorSpan(0xFF4285F4.toInt()), length - 1, length, 0)
        }
        background = shape(Color.WHITE, r = 18).apply { setStroke(dp(1), 0xFFE2E2E8.toInt()) }
    }

    private fun openSheet(withGoogle: Boolean) {
        if (sheet != null) return
        val shade = FrameLayout(context).apply { setBackgroundColor(0x99000000.toInt()); isClickable = true }
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(12), dp(24), dp(24)); isClickable = true
            background = GradientDrawable().apply {
                setColor(Color.WHITE); val r = 34 * d
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
        }
        box.addView(View(context).apply { background = shape(0xFFDCDCE2.toInt(), r = 3) },
            LinearLayout.LayoutParams(dp(40), dp(5)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        fun center(v: TextView, top: Int) { v.textAlignment = TEXT_ALIGNMENT_CENTER; box.put(v, top) }
        center(label(if (withGoogle) "كمّل بحساب جوجل" else "اعمل حسابك", 24f, INK, true), 24)
        center(label("خطوة واحدة وتبدأ مذاكرتك", 14f, GREY), 6)
        val mail = field("البريد الإلكتروني", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        val pass = field("كلمة السر", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        var busy = false
        fun go(b: TextView) {
            if (busy) return
            busy = true; keyboardOff(); b.text = "◌  بندخّلك…"
            postDelayed({ b.text = "✓  تم" }, 1300)
            postDelayed({ closeSheet { step(0) } }, 2100)
        }
        if (!withGoogle) {
            box.put(mail, 24); box.put(pass, 12)
            box.put(button("إنشاء الحساب", 0xFF26262E.toInt(), 0xFF0B0B0F.toInt()) { b ->
                if (!android.util.Patterns.EMAIL_ADDRESS.matcher(mail.text).matches()) mail.error = "اكتب إيميل صحيح"
                else if (pass.text.length < 6) pass.error = "6 حروف على الأقل"
                else go(b)
            }, 20)
            center(label("أو", 13f, GREY), 12)
        }
        lateinit var g: TextView
        g = google { go(g) }
        box.put(g, if (withGoogle) 28 else 12)
        center(label("نسخة تجربة: مفيش حساب بيتعمل", 12f, GREY), 16)
        shade.addView(box, LayoutParams(-1, -2, Gravity.BOTTOM))
        shade.setOnClickListener { closeSheet() }
        addView(shade, LayoutParams(-1, -1))
        sheet = shade
        shade.alpha = 0f; shade.animate().alpha(1f).setDuration(250).start()
        box.translationY = 600 * d
        box.animate().translationY(0f).setDuration(480).setInterpolator(DecelerateInterpolator(2.2f)).start()
    }

    private fun closeSheet(then: () -> Unit = {}) {
        val s = sheet ?: return
        s.animate().alpha(0f).setDuration(260).withEndAction { removeView(s); sheet = null; then() }.start()
    }

    // ---------- الخطوات ----------
    private val titles = listOf("اسمك", "سنتك الدراسية", "رقم ولي الأمر")

    private fun step(i: Int) {
        bg.wheel(false)
        clear()
        bg.show(intArrayOf(0, 1, 3)[i])
        body.put(label("كمّل\nحسابك", 15f, Color.WHITE, true), 0)
        val bar = LinearLayout(context)
        for (k in 0..2) bar.addView(View(context).apply { background = shape(if (k <= i) Color.WHITE else 0x55FFFFFF, r = 3) },
            LinearLayout.LayoutParams(0, dp(5), 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
        body.put(bar, 14)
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
        bg.show(-1)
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

    // ---------- الهالة اللي فوق ----------
    private inner class Back(context: Context) : View(context) {
        private val tones = arrayOf(
            0xFF14D6F7.toInt() to 0xFF0A63F0.toInt(), 0xFFFFBE0B.toInt() to 0xFFFF5A3C.toInt(),
            0xFF5BE3A8.toInt() to 0xFF0C9F86.toInt(), 0xFF7410F0.toInt() to 0xFFB45CFF.toInt())
        private var current = -1
        private var previous = -1
        private var mix = 1f
        private var anim: ValueAnimator? = null
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var spinning = false
        private var since = 0L

        fun wheel(on: Boolean) { spinning = on; since = android.os.SystemClock.uptimeMillis(); invalidate() }

        /** المميزات بتلف فوق بنعومة ولون الهالة ماشي معاها. */
        private fun words(c: Canvas) {
            val time = (android.os.SystemClock.uptimeMillis() - since) / 2000f
            val n = time.toInt()
            val move = ((time - n - .55f) / .45f).coerceIn(0f, 1f)
            val f = move * move * move * (move * (move * 6 - 15) + 10)
            show((if (move > 0f) n + 1 else n) % 4)
            paint.typeface = context.resources.readex(700); paint.textAlign = Paint.Align.CENTER
            val mid = width / 2f
            for (k in -2..3) {
                val off = k - f
                val near = (1f - kotlin.math.abs(off)).coerceIn(0f, 1f)
                val alpha = (255 * (1f - .7f * kotlin.math.abs(off)).coerceIn(0f, 1f)).toInt()
                if (alpha == 0) continue
                val item = Math.floorMod(n + k, 4)
                val y = height * .27f + off * 62 * d
                paint.color = Color.WHITE; paint.alpha = alpha
                paint.textSize = (24 + 18 * near) * d
                c.drawText(names[item], mid, y + paint.textSize * .34f, paint)
                if (near > 0f) { // أيقونة الميزة الحالية فوقها
                    val a = (255 * near).toInt()
                    val top = height * .27f - 156 * d
                    paint.color = Color.WHITE; paint.alpha = a
                    c.drawRoundRect(mid - 34 * d, top, mid + 34 * d, top + 68 * d, 22 * d, 22 * d, paint)
                    c.save(); c.translate(mid - 18 * d, top + 16 * d); c.scale(1.5f * d, 1.5f * d)
                    glyph(c, paint, item, colors[item], a)
                    c.restore()
                }
            }
        }

        fun show(i: Int) {
            if (i == current) return
            previous = current; current = i; mix = 0f
            anim?.cancel()
            anim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 900; interpolator = DecelerateInterpolator()
                addUpdateListener { mix = it.animatedValue as Float; invalidate() }
                start()
            }
        }

        private fun halo(c: Canvas, i: Int, strength: Float, drop: Float) {
            if (i < 0 || strength <= 0f) return
            val (top, deep) = tones[i]
            paint.color = Color.BLACK; paint.alpha = (255 * strength).toInt()
            paint.shader = RadialGradient(width / 2f, -height * (1f - drop) * .25f, height * .62f,
                intArrayOf(top, top, deep, deep and 0xFFFFFF), floatArrayOf(0f, .28f, .56f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            paint.shader = null
        }

        override fun onDraw(c: Canvas) {
            c.drawColor(0xFFF7F7F9.toInt())
            halo(c, previous, 1f - mix, 1f)
            halo(c, current, mix, 1f)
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
