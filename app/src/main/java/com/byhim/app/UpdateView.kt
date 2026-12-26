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
    private var leaveAt = -1f
    private var after: (() -> Unit)? = null
    private var gone = false

    /** Plays the exit animation, then opens the installer. */
    fun leave(then: () -> Unit) {
        leaveAt = time; after = then; gone = false; invalidate()
    }

    /** Back from the installer without updating. */
    fun arrive() {
        if (!gone) return
        gone = false; leaveAt = -1f; swirl = 0f; scatter(); invalidate()
    }

    override fun onDraw(c: Canvas) {
        tick()
        val busy = state == State.DOWNLOADING || state == State.VERIFYING
        val out = if (leaveAt < 0f) 0f else ((time - leaveAt) / .9f).coerceIn(0f, 1f)
        swirl = ease(out)
        c.save(); c.scale(d, d)
        scene(c)
        halo(c, if (state == State.DOWNLOADING) progress else if (leaveAt >= 0f) out else .15f, 1f)
        val base = h - bottomInset - 28
        primary.set(24f, base - 52, w - 24, base)
        val items = changelog.split('\n', '|').filter { it.isNotBlank() }.take(3)
        val top = primary.top - 40 - items.size * 54
        val enter = ease((time - .3f) / .7f) * (1 - out)
        panel(c, "تحديث", "جديد", "الإصدار $toVersion جاهز ليك", top - 14, enter)
        if (leaveAt < 0f) cards(c, items, top, time - .5f)
        val note = if (leaveAt >= 0f) "هنرجعلك حالًا…" else when (state) {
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
            ease((time - .5f) / .7f) * (1 - out), pressed === primary && !busy)
        secondary.setEmpty()
        if (state != State.VERIFYING && leaveAt < 0f) {
            val y = max(topInset, 28f) + 12
            secondary.set(20f, y, 92f, y + 34)
            glass(c, secondary, if (state == State.DOWNLOADING) "إلغاء" else "لاحقًا")
        }
        c.restore()
        if (out >= 1f) after?.let { after = null; gone = true; post(it) }
        postInvalidateOnAnimation()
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
