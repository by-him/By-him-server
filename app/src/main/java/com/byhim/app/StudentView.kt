package com.byhim.app

import android.app.Activity
import android.content.ContentValues
import android.graphics.*
import android.provider.MediaStore
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private const val DB = "https://omqr-8a2ba-default-rtdb.firebaseio.com/appStudents"
private val GOLD = 0xFFE8B84B.toInt()
private val GREEN = 0xFF0E4A45.toInt()

private data class Student(val code: String, val name: String, val grade: String)

/** كارنيه الطالب: مسح أو تسجيل، وبعدين تحقق من الداتا بيز. */
class StudentView(private val activity: Activity) : FrameLayout(activity) {
    private val card = CardFace()
    private val status = label("امسح الكارنيه، أو سجّل لو أنت جديد")
    private val actions = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private val prefs = activity.getSharedPreferences("byhim_student", 0)
    private val d = resources.displayMetrics.density

    init {
        isClickable = true
        addView(object : View(activity) {
            private var back: Bitmap? = null
            override fun onDraw(c: Canvas) {
                val b = back ?: PixelBack.make(resources, width.toFloat(), height.toFloat(), GREEN).also { back = it }
                c.drawBitmap(b, null, Rect(0, 0, width, height), null)
                c.drawColor(0xB0081412.toInt())
            }
        })
        val column = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setGravity(Gravity.CENTER)
            setPadding(dp(24), dp(48), dp(24), dp(32))
        }
        column.addView(card, LinearLayout.LayoutParams(-1, dp(210)))
        column.addView(status)
        column.addView(actions)
        addView(ScrollView(activity).apply { isFillViewport = true; addView(column) })
        val saved = prefs.getString("qr", null)
        if (saved != null) verify(saved) else home()
    }

    private fun dp(v: Int) = (v * d).toInt()
    private fun label(t: String) = TextView(activity).apply {
        text = t; setTextColor(Color.WHITE); textSize = 16f; setGravity(Gravity.CENTER)
        setPadding(0, (20 * resources.displayMetrics.density).toInt(), 0, 20)
    }
    private fun button(t: String, run: () -> Unit) {
        actions.addView(Button(activity).apply { text = t; setOnClickListener { Buzz.tap(activity); run() } })
    }

    private fun home() {
        actions.removeAllViews()
        button("امسح الكارنيه") {
            GmsBarcodeScanning.getClient(activity).startScan()
                .addOnSuccessListener { verify(it.rawValue.orEmpty()) }
                .addOnFailureListener { status.text = "الماسح مش شغال دلوقتي، جرّب تاني" }
        }
        button("أنا طالب جديد") { register() }
    }

    private fun register() {
        actions.removeAllViews()
        status.text = "أنت جديد، سجّل الأول"
        fun field(h: String, type: Int) = EditText(activity).apply {
            hint = h; inputType = type; setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY)
            actions.addView(this)
        }
        val name = field("الاسم", InputType.TYPE_CLASS_TEXT)
        val phone = field("رقم الموبايل", InputType.TYPE_CLASS_PHONE)
        val grades = listOf("أولى ثانوي", "تانية عام", "تانية بكالوريا", "تالتة ثانوي")
        val grade = RadioGroup(activity)
        grades.forEachIndexed { i, g -> grade.addView(RadioButton(activity).apply { id = i + 1; text = g; setTextColor(Color.WHITE) }) }
        grade.check(1)
        actions.addView(grade)
        button("سجّل") {
            val n = name.text.toString().trim().replace("|", " ")
            val p = phone.text.toString().trim()
            if (n.length < 3 || !p.matches(Regex("01\\d{9}"))) { status.text = "اكتب الاسم ورقم موبايل صحيح"; return@button }
            val code = (10000000 + java.security.SecureRandom().nextInt(90000000)).toString()
            val body = JSONObject().put("name", n).put("phone", p).put("grade", grades[grade.checkedRadioButtonId - 1])
                .put("createdAt", JSONObject().put(".sv", "timestamp"))
            status.text = "بنسجّلك…"
            actions.visibility = View.INVISIBLE
            request("$DB/$code.json", body.toString()) { ok ->
                actions.visibility = View.VISIBLE
                if (ok != null) verify("BYHIM|$code|$n") else status.text = "التسجيل ما تمش، راجع النت"
            }
        }
        button("رجوع") { status.text = "امسح الكارنيه، أو سجّل لو أنت جديد"; home() }
    }

    /** body = null يعني قراءة، غير كده كتابة. النتيجة null لو فشل. */
    private fun request(url: String, body: String?, done: (String?) -> Unit) {
        thread {
            val result = runCatching {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 10000; c.readTimeout = 10000
                if (body != null) {
                    c.requestMethod = "PUT"; c.doOutput = true
                    c.outputStream.use { it.write(body.toByteArray()) }
                }
                c.inputStream.bufferedReader().use { it.readText() }
            }.getOrNull()
            post { done(result) }
        }
    }

    private fun verify(qr: String) {
        val parts = qr.split("|")
        if (parts.size != 3 || parts[0] != "BYHIM" || !parts[1].matches(Regex("\\d{8}"))) {
            status.text = "ده مش كارنيه BY HIM"; home(); return
        }
        actions.removeAllViews()
        status.text = "بنطابق الكارنيه مع قاعدة البيانات…"
        request("$DB/${parts[1]}.json", null) { text ->
            if (text == null) {
                status.text = "مفيش نت"; button("جرّب تاني") { verify(qr) }; return@request
            }
            val j = runCatching { JSONObject(text) }.getOrNull()
            if (j == null || j.optString("name") != parts[2]) {
                prefs.edit().remove("qr").apply()
                status.text = "الكارنيه مش مطابق. أنت جديد؟ سجّل الأوان"; home(); return@request
            }
            prefs.edit().putString("qr", qr).apply()
            card.reveal(Student(parts[1], parts[2], j.optString("grade")), qr)
            status.text = "✓ الكود   ✓ الاسم   ✓ الصف"
            if (android.os.Build.VERSION.SDK_INT >= 29) button("احفظ الكارنيه في الصور") { save() }
            button("ادخل") {
                actions.removeAllViews()
                status.text = "أهلاً ${parts[2]}. الصفحة الرئيسية هي الخطوة الجاية"
            }
        }
    }

    private fun save() {
        val bitmap = Bitmap.createBitmap(card.width, card.height, Bitmap.Config.ARGB_8888)
        card.draw(Canvas(bitmap))
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "byhim-card.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        }
        val ok = runCatching {
            val uri = activity.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
            activity.contentResolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.isSuccess
        status.text = if (ok) "الكارنيه اتحفظ" else "ما اتحفظش"
    }

    private inner class CardFace : View(activity) {
        private var student: Student? = null
        private var code: Bitmap? = null
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun reveal(s: Student, qr: String) {
            val m = QRCodeWriter().encode(qr, BarcodeFormat.QR_CODE, 240, 240, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.MARGIN to 1))
            val b = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
            for (x in 0 until 240) for (y in 0 until 240) b.setPixel(x, y, if (m.get(x, y)) Color.BLACK else Color.WHITE)
            // الكارت يلف: الشعار يختفي والبيانات تظهر
            animate().rotationY(90f).setDuration(250).withEndAction {
                student = s; code = b; invalidate(); rotationY = -90f
                animate().rotationY(0f).setDuration(250).start()
            }.start()
        }

        private fun text(c: Canvas, t: String, x: Float, y: Float, size: Float, color: Int, align: Paint.Align) {
            paint.style = Paint.Style.FILL; paint.color = color; paint.textSize = size * d; paint.textAlign = align
            paint.typeface = Typeface.DEFAULT_BOLD
            c.drawText(t, x, y, paint)
        }

        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            val shape = Path().apply { addRoundRect(0f, 0f, w, h, 22 * d, 22 * d, Path.Direction.CW) }
            c.clipPath(shape)
            c.drawColor(if (student == null) GREEN else 0xFF101312.toInt())
            val wave = Path().apply {
                if (student == null) { moveTo(w * .62f, h); cubicTo(w * .82f, h * .95f, w * .74f, h * .6f, w, h * .42f); lineTo(w, h) }
                else { moveTo(0f, 0f); lineTo(w * .36f, 0f); cubicTo(w * .55f, h * .35f, w * .22f, h * .65f, w * .42f, h); lineTo(0f, h) }
                close()
            }
            paint.style = Paint.Style.FILL; paint.color = if (student == null) GOLD else GREEN
            c.drawPath(wave, paint)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 2 * d; paint.color = GOLD
            c.drawPath(wave, paint)
            val s = student
            if (s == null) {
                text(c, "BY HIM", w / 2, h * .52f, 38f, GOLD, Paint.Align.CENTER)
                text(c, "كارنيه الطالب", w / 2, h * .68f, 14f, Color.WHITE, Paint.Align.CENTER)
            } else {
                text(c, "BY HIM", w * .18f, h * .24f, 18f, GOLD, Paint.Align.CENTER)
                code?.let { c.drawBitmap(it, null, RectF(w * .04f, h * .40f, w * .04f + h * .48f, h * .88f), null) }
                text(c, s.name, w * .95f, h * .30f, 17f, Color.WHITE, Paint.Align.RIGHT)
                text(c, s.grade, w * .95f, h * .48f, 13f, GOLD, Paint.Align.RIGHT)
                text(c, s.code, w * .95f, h * .72f, 15f, Color.WHITE, Paint.Align.RIGHT)
            }
        }
    }
}
