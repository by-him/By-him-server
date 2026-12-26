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
    var changelog = ""

    private val primary = RectF()
    private val secondary = RectF()
    private var pressed: RectF? = null
    private var wavep = 0f
    private var leaving = false
    private var after: (() -> Unit)? = null
    private var before = 0f

    /** The wave covers the screen, then the installer opens. */
    fun leave(then: () -> Unit) { after = then; leaving = true; invalidate() }

    /** Back without installing: the wave goes back down. */
    fun arrive() { if (after == null) { leaving = false; invalidate() } }

    private fun content(c: Canvas) {
        val busy = state == State.DOWNLOADING || state == State.VERIFYING
        val items = changelog.split('\n', '|').filter { it.isNotBlank() }.take(3).joinToString("\n") { "• $it" }
        page(c, toVersion, "تحديث جديد", items, time / 1.8f, primary.top - 46)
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
            ease((time - .6f) / .8f), pressed === primary && !busy)
    }

    private fun scene(c: Canvas) {
        content(c)
        wave(c, wavep, null)
        if (leaving) label(c, "بنفتح المثبّت…", w / 2, h / 2, 16f, 600, alpha(Color.WHITE, (wavep / covered - .8f) * 5))
    }

    override fun onDraw(c: Canvas) {
        val old = time
        tick()
        val step = (time - old) / 3.6f
        wavep = if (leaving) min(covered, wavep + step) else max(0f, wavep - step)
        val base = h - bottomInset - 28
        primary.set(24f, base - 52, w - 24, base)
        secondary.setEmpty()
        c.save(); c.scale(d, d)
        val t = (time / 1.5f).coerceIn(0f, 1f)
        val open = t * t * t * (t * (t * 6 - 15) + 10)
        val cx = w / 2; val cy = h * .62f; val radius = open * hypot(w, h)
        c.save()
        if (open < 1f) c.clipPath(Path().apply { addCircle(cx, cy, radius, Path.Direction.CW) })
        scene(c)
        c.restore()
        if (open < 1f) {
            paint.style = Paint.Style.STROKE
            for (k in 0..2) {
                paint.strokeWidth = 6f - k * 1.8f
                paint.color = alpha(accent, (1f - open) * (1f - k * .25f))
                c.drawCircle(cx, cy, radius + k * 22, paint)
            }
            paint.style = Paint.Style.FILL
        }
        if (open == 1f && state != State.VERIFYING && !leaving && wavep == 0f)
            chip(c, secondary, if (state == State.DOWNLOADING) "إلغاء" else "لاحقًا") { scene(it) }
        c.restore()
        if (leaving && wavep >= covered) after?.let { after = null; post(it) }
        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.x / d; val y = e.y / d
        val hit = when {
            !leaving && primary.contains(x, y) && state != State.DOWNLOADING && state != State.VERIFYING -> primary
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
