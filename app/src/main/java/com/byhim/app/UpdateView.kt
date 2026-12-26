package com.byhim.app

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.animation.DecelerateInterpolator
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
    private var entered = false

    fun leave(then: () -> Unit) { after = then; leaving = true; invalidate() }

    fun arrive() { if (after == null) { leaving = false; invalidate() } }

    /** Slides up over the app. */
    override fun onSizeChanged(nw: Int, nh: Int, ow: Int, oh: Int) {
        super.onSizeChanged(nw, nh, ow, oh)
        if (!entered && nh > 0) {
            entered = true
            translationY = nh.toFloat()
            animate().translationY(0f).setDuration(550).setInterpolator(DecelerateInterpolator(2f)).start()
        }
    }

    override fun onDraw(c: Canvas) {
        val old = time
        tick()
        val step = (time - old) / 2.4f
        wavep = if (leaving) min(covered, wavep + step) else max(0f, wavep - step)
        val base = h - bottomInset - 28
        primary.set(24f, base - 56, w - 24, base)
        secondary.setEmpty()
        c.save(); c.scale(d, d)
        val items = changelog.split('\n', '|').filter { it.isNotBlank() }.take(3).joinToString("\n") { "• $it" }
        page(c, toVersion, "تحديث جديد", items, primary.top - 52)
        val note = when (state) {
            State.PERMISSION -> "اسمح لـ BY HIM يثبّت التطبيقات وارجع هنا."
            State.READY -> "بياناتك هتفضل زي ما هي."
            State.DOWNLOADING, State.FAILED -> detail
            else -> "من $fromVersion إلى $toVersion"
        }
        label(c, note, w / 2, primary.top - 18, 14f, 500, 0xFFC5D3CE.toInt())
        val action = when (state) {
            State.AVAILABLE -> "حدّث دلوقتي"
            State.PERMISSION -> "افتح الإعدادات"
            State.READY -> "ثبّت دلوقتي"
            State.FAILED -> "جرّب تاني"
            State.DOWNLOADING -> "جاري التنزيل ${(progress * 100).roundToInt()}%"
            State.VERIFYING -> "بنتأكد من الملف…"
        }
        pill(c, primary, action, if (state == State.DOWNLOADING) progress else 1f)
        wave(c, wavep, null)
        if (!leaving && wavep == 0f && state != State.VERIFYING)
            chip(c, secondary, if (state == State.DOWNLOADING) "إلغاء" else "لاحقًا", 0f)
        if (leaving && wavep >= covered) label(c, "بنفتح المثبّت…", w / 2, h / 2, 18f, 700, Color.WHITE)
        c.restore()
        if (leaving && wavep >= covered) after?.let { after = null; post(it) }
        if ((leaving && wavep < covered) || (!leaving && wavep > 0f)) postInvalidateOnAnimation()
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
        return true
    }
}
