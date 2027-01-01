package com.byhim.app

import android.app.Activity
import android.content.ContentValues
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.provider.MediaStore
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private const val DB = "https://omqr-8a2ba-default-rtdb.firebaseio.com/appStudents"

/** كارنيه الطالب: مسح أو تسجيل، وبعدين تحقق من الداتا بيز. */
class StudentView(private val activity: Activity) : FrameLayout(activity) {
    private val prefs = activity.getSharedPreferences("byhim_student", 0)
    private val d = resources.displayMetrics.density
    private val stage = CardStage(activity)
    private val title = label(20f, 700, Color.WHITE)
    private val status = label(13f, 400, 0xFFAAAAAA.toInt())
    private val actions = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

    init {
        isClickable = true
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        background = GradientDrawable().apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = 420 * d
            setGradientCenter(.5f, .3f)
            colors = intArrayOf(0xFF242424.toInt(), 0xFF050505.toInt())
        }
        val column = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(32), 0, dp(28))
        }
        column.addView(stage, LinearLayout.LayoutParams(-1, dp(390)))
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), 0, dp(24), 0)
            addView(title); addView(status); addView(actions)
        }
        column.addView(panel)
        addView(ScrollView(activity).apply { isFillViewport = true; addView(column) })
        val saved = prefs.getString("qr", null)
        if (saved != null) verify(saved) else home()
    }

    private fun dp(v: Int) = (v * d).toInt()

    private fun label(size: Float, weight: Int, color: Int) = TextView(activity).apply {
        textSize = size; typeface = resources.readex(weight); setTextColor(color); gravity = Gravity.CENTER
        setPadding(0, 0, 0, (8 * resources.displayMetrics.density).toInt())
    }

    private fun say(head: String, text: String = "") { title.text = head; status.text = text }

    private fun button(t: String, main: Boolean = true, run: () -> Unit) {
        val view = TextView(activity).apply {
            text = t; textSize = 15f; typeface = resources.readex(700); gravity = Gravity.CENTER
            setTextColor(if (main) Color.BLACK else Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = 16 * d
                setColor(if (main) Color.WHITE else 0xFF1A1A1A.toInt())
            }
            setOnClickListener { Buzz.tap(activity); run() }
        }
        actions.addView(view, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(10) })
    }

    private fun stageHeight(v: Int) { stage.layoutParams = stage.layoutParams.apply { height = dp(v) } }

    private fun home() {
        actions.removeAllViews()
        stageHeight(390)
        stage.reset()
        say("أهلًا بيك في BY HIM", "امسح الكارنيه، أو سجّل لو أنت جديد")
        button("امسح الكارنيه") { scan() }
        button("أنا طالب جديد", false) { register() }
    }

    private fun scan() {
        GmsBarcodeScanning.getClient(activity).startScan()
            .addOnSuccessListener { verify(it.rawValue.orEmpty()) }
            .addOnFailureListener { status.text = "الماسح مش شغال دلوقتي، جرّب تاني" }
    }

    private fun register() {
        actions.removeAllViews()
        stage.reset()
        stageHeight(250)
        say("طالب جديد", "سجّل وهنعملك كارنيه")
        fun field(h: String, type: Int) = EditText(activity).apply {
            hint = h; inputType = type; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
            typeface = resources.readex(400)
            actions.addView(this)
        }
        val name = field("الاسم", InputType.TYPE_CLASS_TEXT)
        val phone = field("رقم الموبايل", InputType.TYPE_CLASS_PHONE)
        val parent = field("موبايل ولي الأمر (اختياري)", InputType.TYPE_CLASS_PHONE)
        val grades = listOf("أولى ثانوي", "تانية عام", "تانية بكالوريا", "تالتة ثانوي")
        val grade = RadioGroup(activity)
        grades.forEachIndexed { i, g -> grade.addView(RadioButton(activity).apply { id = i + 1; text = g; setTextColor(Color.WHITE) }) }
        grade.check(1)
        actions.addView(grade)
        button("سجّل") {
            val n = name.text.toString().trim().replace("|", " ")
            val p = phone.text.toString().trim()
            val pp = parent.text.toString().trim()
            val mobile = Regex("01\\d{9}")
            if (n.length < 3 || !p.matches(mobile) || (pp.isNotEmpty() && !pp.matches(mobile))) {
                status.text = "اكتب الاسم ورقم موبايل صحيح"; return@button
            }
            val code = (10000000 + java.security.SecureRandom().nextInt(90000000)).toString()
            val g = grades[grade.checkedRadioButtonId - 1]
            val body = JSONObject().put("name", n).put("phone", p).put("grade", g)
                .put("createdAt", JSONObject().put(".sv", "timestamp"))
            if (pp.isNotEmpty()) body.put("parentPhone", pp)
            status.text = "بنسجّلك…"
            actions.visibility = View.INVISIBLE
            request("$DB/$code.json", body.toString()) { ok ->
                actions.visibility = View.VISIBLE
                if (ok == null) { status.text = "التسجيل ما تمش، راجع النت"; return@request }
                val qr = "BYHIM|$code|$n"
                prefs.edit().putString("qr", qr).apply()
                actions.removeAllViews()
                stageHeight(390)
                say("", "بنطبع الكارنيه…")
                val card = CardData(n, "حساب موثّق", g, code, p, pp, qr)
                stage.play(stage.intro() + stage.printNew(card) + stage.stamp(Seal.OK)) { welcome(n) }
            }
        }
        button("رجوع", false) { home() }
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
        actions.removeAllViews()
        stageHeight(390)
        stage.reset()
        val parts = qr.split("|")
        if (parts.size != 3 || parts[0] != "BYHIM" || !parts[1].matches(Regex("\\d{8}"))) {
            say("", "بنقرا الكارنيه…")
            stage.play(stage.intro() + stage.scanQr()) { reject() }
            return
        }
        say("", "بنمسح الكارنيه…")
        var answer: String? = null
        var answered = false
        var scanned = false
        fun finish() { if (answered && scanned) result(qr, parts, answer) }
        request("$DB/${parts[1]}.json", null) { answer = it; answered = true; finish() }
        stage.play(stage.intro() + stage.scanQr()) { scanned = true; finish() }
    }

    private fun result(qr: String, parts: List<String>, text: String?) {
        if (text == null) {
            stage.play(stage.readData(CardData("مستني النت", "ما قدرناش نتأكد", qr = qr)) + stage.stamp(Seal.OFFLINE)) {
                say("مفيش اتصال", "افتح النت وجرّب تاني")
                button("جرّب تاني") { verify(qr) }
            }
            return
        }
        if (text.trim() == "null") { unknown(); return }
        val j = runCatching { JSONObject(text) }.getOrNull()
        if (j == null || j.optString("name") != parts[2]) { reject(); return }

        val stopped = j.optBoolean("stopped")
        val card = CardData(parts[2], if (stopped) "الحساب موقوف مؤقتًا" else "حساب موثّق",
            j.optString("grade"), parts[1], j.optString("phone"), j.optString("parentPhone"), qr)
        prefs.edit().putString("qr", qr).apply()
        status.text = "بنقرا البيانات…"
        stage.play(stage.readData(card) + stage.stamp(if (stopped) Seal.STOP else Seal.OK)) {
            Buzz.done(activity)
            if (stopped) {
                say("حسابك موقوف", "كلّم الأستاذ علشان يرجّعه")
                button("جرّب تاني") { verify(qr) }
            } else welcome(parts[2])
        }
    }

    private fun welcome(name: String) {
        actions.removeAllViews()
        say("تم التحقق يا ${name.substringBefore(' ')}", "بياناتك كلها مطابقة")
        button("ادخل") {
            actions.removeAllViews()
            say("أهلاً $name", "الصفحة الرئيسية هي الخطوة الجاية")
        }
        if (android.os.Build.VERSION.SDK_INT >= 29) button("احفظ الكارنيه في الصور", false) { save() }
    }

    /** الكارنيه سليم الشكل بس مفيش حساب بيه. */
    private fun unknown() {
        prefs.edit().remove("qr").apply()
        say("", "بندور على حسابك…")
        val blank = CardData("اسمك هنا", "كارنيه جديد")
        stage.play(stage.searching() + stage.printNew(blank) + stage.stamp(Seal.NEW)) {
            say("كارنيهك الجديد جاهز", "مفيش حساب بالكارنيه ده، كمّل بياناتك علشان تفعّله")
            button("كمّل التسجيل") { register() }
            button("رجوع", false) { home() }
        }
    }

    private fun reject() {
        prefs.edit().remove("qr").apply()
        stage.play(stage.readData(CardData("بيانات غير مطابقة", "الكارنيه مرفوض")) + stage.stamp(Seal.BAD)) {
            say("الكارنيه ده مش صحيح", "امسح الكارنيه الأصلي أو كلّم الأستاذ")
            button("امسح تاني") { home(); scan() }
            button("رجوع", false) { home() }
        }
    }

    private fun save() {
        val bitmap = stage.snapshot()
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
}
