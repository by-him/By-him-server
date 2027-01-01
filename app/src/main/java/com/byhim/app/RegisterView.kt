package com.byhim.app

import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*

/** التسجيل: دخول ← ترحيب ← تعريف ← 3 خطوات ← تجهيز الحساب. */
class RegisterView(context: Context) : FrameLayout(context) {
    var onClose: () -> Unit = {}
    private val d = resources.displayMetrics.density
    private var page = 0
    private val INK = 0xFF151519.toInt()
    private val DARK = 0xFF18181C.toInt()
    private val RED = 0xFFE5484D.toInt()
    private val BLUE = 0xFF3465F0.toInt()
    private val GREY = 0xFF8A8A93.toInt()

    init { isClickable = true; layoutDirection = LAYOUT_DIRECTION_RTL; show(0) }

    private fun dp(v: Int) = (v * d).toInt()
    private fun round(color: Int, r: Int = 28) = GradientDrawable().apply { setColor(color); cornerRadius = r * d }

    private fun label(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        text = t; textSize = size; setTextColor(color); setLineSpacing(dp(4).toFloat(), 1f)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        textAlignment = TEXT_ALIGNMENT_VIEW_START
    }

    private fun button(t: String, bg: Int, fg: Int, tap: () -> Unit) = label(t, 16f, fg, true).apply {
        background = round(bg); textAlignment = TEXT_ALIGNMENT_CENTER; gravity = Gravity.CENTER
        minHeight = dp(54); isClickable = true; isFocusable = true
        setOnClickListener { Buzz.tap(context); tap() }
    }

    private fun field(hint: String, type: Int) = EditText(context).apply {
        this.hint = hint; inputType = type; textSize = 15f
        setTextColor(if (page == 0) Color.WHITE else INK); setHintTextColor(GREY)
        background = round(if (page == 0) 0xFF17171A.toInt() else 0xFFF1F1F4.toInt(), 14)
        setPadding(dp(16), dp(16), dp(16), dp(16))
    }

    private fun LinearLayout.put(v: View, top: Int = 12, h: Int = -2) =
        addView(v, LinearLayout.LayoutParams(-1, h).apply { topMargin = dp(top) })

    private fun LinearLayout.space() = addView(View(context), LinearLayout.LayoutParams(1, 0, 1f))

    private fun gradient(vararg c: Int) = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, c)

    private fun show(n: Int) {
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(windowToken, 0)
        page = n; removeAllViews()
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(40), dp(24), dp(28)) }
        when (n) {
            0 -> login(box)
            1 -> welcome(box)
            in 2..4 -> tour(box, n - 2)
            in 5..7 -> step(box, n - 5)
            else -> setup(box)
        }
        addView(ScrollView(context).apply { isFillViewport = true; addView(box) }, LayoutParams(-1, -1))
        box.alpha = 0f; box.translationY = dp(24).toFloat()
        box.animate().alpha(1f).translationY(0f).setDuration(320).start()
    }

    private fun login(b: LinearLayout) {
        setBackgroundColor(Color.BLACK)
        // الصورة اللي فوق: مشهد الليل بتاع التطبيق
        val art = BitmapFactory.decodeResource(resources, R.drawable.coming, BitmapFactory.Options().apply { inScaled = false })
        val top = Bitmap.createBitmap(art, 0, 90, 180, 190)
        b.setPadding(dp(24), 0, dp(24), dp(28))
        b.addView(ImageView(context).apply {
            setImageDrawable(android.graphics.drawable.BitmapDrawable(resources, top).apply { isFilterBitmap = false })
            scaleType = ImageView.ScaleType.CENTER_CROP
            foreground = gradient(0, 0, Color.BLACK)
        }, LinearLayout.LayoutParams(-1, dp(250)).apply { setMargins(dp(-24), 0, dp(-24), 0) })
        b.put(label("أهلاً بيك تاني", 28f, Color.WHITE, true).apply { textAlignment = TEXT_ALIGNMENT_CENTER }, 0)
        val mail = field("البريد الإلكتروني", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        val pass = field("كلمة السر", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        b.put(mail, 24); b.put(pass)
        b.put(button("كمّل بالإيميل", RED, Color.WHITE) {
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(mail.text).matches()) mail.error = "اكتب إيميل صحيح"
            else if (pass.text.length < 6) pass.error = "6 حروف على الأقل"
            else show(1)
        }, 28)
        b.put(button("G   كمّل بجوجل", 0xFF111113.toInt(), Color.WHITE) {
            Toast.makeText(context, "الدخول بجوجل لسه متوصلش", Toast.LENGTH_SHORT).show()
        })
        b.space()
        b.put(button("معندكش حساب؟ سجّل", Color.TRANSPARENT, RED) { show(1) })
    }

    private fun welcome(b: LinearLayout) {
        setBackgroundDrawable(gradient(Color.BLACK, Color.BLACK, BLUE, 0xFFF0F0F2.toInt(), 0xFFF0F0F2.toInt()))
        b.space()
        b.put(label("اتعلّم.\nامتحن.\nاتفوّق.", 44f, INK))
        b.put(label("محاضراتك وامتحاناتك ونتايجك\nكلها في مكان واحد.", 16f, INK, true), 16)
        b.put(button("التالي", BLUE, Color.WHITE) { show(2) }, 28)
    }

    private fun tour(b: LinearLayout, i: Int) {
        setBackgroundColor(DARK)
        val title = listOf("محاضراتك مترتبة\nوحدة بوحدة", "امتحن واعرف\nمستواك على طول", "JIN معاك\nوقت ما تحتاجه")[i]
        val cards = listOf(
            listOf("▶  المحاضرة الجديدة", "✓  المحاضرة اللي خلصتها", "◷  محاضرة قريباً"),
            listOf("✎  امتحان متاح", "★  درجتك ونتيجتك", "↗  تحليل مستواك"),
            listOf("اشرحلي النقطة دي", "أكيد! نبدأ واحدة واحدة", "اسأل JIN …"))[i]
        b.put(button("تخطي ‹", Color.TRANSPARENT, Color.WHITE) { show(5) }.apply { textAlignment = TEXT_ALIGNMENT_VIEW_END }, 0)
        b.space()
        cards.forEachIndexed { k, t ->
            val card = label(t, 16f, Color.WHITE).apply { background = round(0xFF2A2A30.toInt(), 18); setPadding(dp(18), dp(20), dp(18), dp(20)) }
            b.put(card)
            card.translationX = dp(if (k % 2 == 0) 60 else -60).toFloat(); card.alpha = 0f
            card.animate().translationX(0f).alpha(1f).setStartDelay(150L + k * 140).setDuration(420).start()
        }
        b.space()
        b.put(label(title, 30f, Color.WHITE, true))
        b.put(label((0..2).joinToString("  ") { if (it == i) "●" else "○" }, 10f, Color.WHITE))
        b.put(button("كمّل", Color.WHITE, INK) { show(page + 1) }, 28)
    }

    private fun step(b: LinearLayout, i: Int) {
        val tint = intArrayOf(0xFF19C3F0.toInt(), 0xFFFF9F1C.toInt(), 0xFF8B2CF5.toInt())[i]
        setBackgroundDrawable(gradient(tint, Color.WHITE, Color.WHITE, Color.WHITE))
        b.space()
        val done = listOf("اسمك", "سنتك الدراسية")
        for (k in 0 until i) b.put(label("✓  ${done[k]}", 14f, GREY), 8)
        b.put(label(listOf("اسمك إيه؟", "انت في سنة كام؟", "رقم ولي الأمر")[i], 28f, INK, true), 24)
        b.put(label(listOf("اكتب اسمك الثلاثي", "اكتب صفك الدراسي", "11 رقم علشان نطمّنه عليك")[i], 14f, GREY), 8)
        val input = field(listOf("الاسم", "الصف", "01xxxxxxxxx")[i], if (i == 2) InputType.TYPE_CLASS_PHONE else InputType.TYPE_CLASS_TEXT)
        b.put(input, 20)
        b.put(button("التالي", INK, Color.WHITE) {
            val v = input.text.toString().trim()
            val ok = when (i) {
                0 -> v.split(Regex("\\s+")).size >= 3
                1 -> v.isNotEmpty()
                else -> v.matches(Regex("01[0125]\\d{8}"))
            }
            if (ok) show(page + 1) else input.error = "راجع البيانات"
        }, 24)
    }

    private fun setup(b: LinearLayout) {
        setBackgroundColor(Color.WHITE)
        b.space()
        val rows = listOf("اسمك", "سنتك الدراسية", "رقم ولي الأمر").map { label("○  $it", 17f, GREY).also { v -> b.put(v, 20) } }
        val status = label("بنجهّز حسابك…", 20f, INK, true)
        b.put(status, 32)
        b.space()
        rows.forEachIndexed { k, v ->
            v.postDelayed({ v.text = v.text.toString().replace("○", "✓"); v.setTextColor(0xFF1FA855.toInt()); Buzz.tap(context) }, 600L * (k + 1))
        }
        status.postDelayed({
            status.text = "بياناتك جاهزة ✓"
            b.put(button("تمام", INK, Color.WHITE) { onClose() })
        }, 2400)
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e)
        if (e.action == KeyEvent.ACTION_UP) { if (page == 0 || page == 8) onClose() else show(page - 1) }
        return true
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); isFocusableInTouchMode = true; requestFocus() }
}
