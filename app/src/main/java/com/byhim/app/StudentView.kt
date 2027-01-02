package com.byhim.app

import android.app.Activity
import android.graphics.Bitmap
import android.widget.FrameLayout
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private const val DB = "https://omqr-8a2ba-default-rtdb.firebaseio.com/appStudents"

/** بعد المقدمة: يتأكد من الكارنيه المحفوظ ويشغّل الحركة المناسبة. */
class StudentView(activity: Activity, from: Bitmap?, spot: android.graphics.RectF) : FrameLayout(activity) {
    private val prefs = activity.getSharedPreferences("byhim_student", 0)
    private val stage = CardStage(activity, from, spot)

    init {
        isClickable = true
        addView(stage, LayoutParams(-1, -1))
        stage.onButton = { kind ->
            when (kind) {
                Kind.OK -> stage.say("الصفحة الرئيسية هي الخطوة الجاية")
                Kind.NEW -> showRegister()
                else -> check()
            }
        }
        check()
    }

    private fun showRegister() {
        val reg = RegisterView(context)
        reg.onClose = { removeView(reg) }
        addView(reg, LayoutParams(-1, -1))
    }

    private fun check() {
        val qr = prefs.getString("qr", null)
        if (qr == null) { newCard(); return }
        val parts = qr.split("|")
        if (parts.size != 3 || parts[0] != "BYHIM" || !parts[1].matches(Regex("\\d{8}"))) { reject(); return }
        thread {
            val text = runCatching {
                val c = URL("$DB/${parts[1]}.json").openConnection() as HttpURLConnection
                c.connectTimeout = 10000; c.readTimeout = 10000
                c.inputStream.bufferedReader().use { it.readText() }
            }.getOrNull()
            post { result(parts[1], parts[2], text) }
        }
    }

    private fun result(code: String, name: String, text: String?) {
        if (text == null) { stage.show(Kind.OFF, CardData("مستني النت")); return }
        if (text.trim() == "null") { prefs.edit().remove("qr").apply(); newCard(); return }
        val j = runCatching { JSONObject(text) }.getOrNull()
        if (j == null || j.optString("name") != name) { reject(); return }
        stage.show(if (j.optBoolean("stopped")) Kind.STOP else Kind.OK,
            CardData(name, j.optString("grade"), code, j.optString("phone"), j.optString("parentPhone")))
    }

    private fun newCard() {
        val code = (10000000 + java.security.SecureRandom().nextInt(90000000)).toString()
        stage.show(Kind.NEW, CardData("طالب جديد", code = code))
    }

    private fun reject() {
        prefs.edit().remove("qr").apply()
        stage.show(Kind.BAD, CardData("بيانات غير مطابقة"))
    }
}
