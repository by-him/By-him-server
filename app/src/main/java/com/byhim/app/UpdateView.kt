package com.byhim.app

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import kotlin.math.*

class UpdateView(context: Context) : SceneView(context) {
    enum class State { AVAILABLE, DOWNLOADING, VERIFYING, PERMISSION, READY, FAILED }

    var onPrimary: () -> Unit = {}
    var onSecondary: () -> Unit = {}
    var state = State.AVAILABLE
        set(v) { field = v; invalidate() }
    var progress = 0f
        set(v) { field = v; invalidate() }
    var detail = ""
        set(v) { field = v; invalidate() }
    var fromVersion = ""
    var toVersion = ""
        set(v) { field = v; word = v }
    var changelog = ""

    private val primary = RectF()
    private val secondary = RectF()
    private var pressed: RectF? = null

    override fun onDraw(c: Canvas) {
        tick()
        val busy = state == State.DOWNLOADING || state == State.VERIFYING
        c.save(); c.scale(d, d)
        scene(c, if (state == State.DOWNLOADING) progress else 1f)
        val base = h - bottomInset - 28
        primary.set(24f, base - 52, w - 24, base)
        val notes = changelog.split('\n', '|').filter { it.isNotBlank() }.joinToString("\n")
        panel(c, "تحديث", "جديد", notes, primary.top - 44, ease((time - .3f) / .7f))
        val note = when (state) {
            State.PERMISSION -> "اسمح لـ BY HIM يثبّت التطبيقات وارجع هنا."
            State.READY -> "بياناتك هتفضل زي ما هي."
            State.DOWNLOADING, State.FAILED -> detail
            else -> "من $fromVersion إلى $toVersion"
        }
        label(c, note, w / 2, primary.top - 16, 12.5f, 400, 0xFF9AA8A3.toInt())
        val action = when (state) {
            State.AVAILABLE -> "حدّث دلوقتي"
            State.PERMISSION -> "افتح الإعدادات"
            State.READY -> "ثبّت دلوقتي"
            State.FAILED -> "جرّب تاني"
            State.DOWNLOADING -> "جاري التنزيل ${(progress * 100).roundToInt()}%"
            State.VERIFYING -> "بنتأكد من الملف…"
        }
        pill(c, primary, action, if (state == State.DOWNLOADING) progress else if (busy) 1f else .3f,
            ease((time - .5f) / .7f), pressed === primary && !busy)
        secondary.setEmpty()
        if (state != State.VERIFYING) {
            secondary.set(20f, topInset + 14, 104f, topInset + 52)
            glass(c, secondary, if (state == State.DOWNLOADING) "إلغاء" else "لاحقًا")
        }
        c.restore()
        if (busy || time < 6f) postInvalidateOnAnimation()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.x / d; val y = e.y / d
        val hit = when {
            primary.contains(x, y) && state != State.DOWNLOADING && state != State.VERIFYING -> primary
            secondary.contains(x, y) -> secondary
            else -> null
        }
        when (e.action) {
            MotionEvent.ACTION_DOWN -> pressed = hit
            MotionEvent.ACTION_UP -> {
                val target = pressed
                pressed = null
                if (target != null && target === hit) {
                    performClick()
                    if (target === primary) onPrimary() else onSecondary()
                }
            }
            MotionEvent.ACTION_CANCEL -> pressed = null
        }
        invalidate()
        return true
    }
}
