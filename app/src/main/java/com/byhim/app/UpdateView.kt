package com.byhim.app

import android.content.Context
import android.content.res.Configuration
import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import kotlin.math.roundToInt

/** iOS-style "Software Update" screen. UpdateManager sets the state; taps come back through callbacks. */
class UpdateView(context: Context) : View(context) {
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

    private val d = resources.displayMetrics.density
    private val face = resources.getFont(R.font.readex)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face }
    private val primary = RectF()
    private val secondary = RectF()
    private var pressed: RectF? = null

    private val dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    private val back = if (dark) 0xFF000000.toInt() else 0xFFF2F2F7.toInt()
    private val card = if (dark) 0xFF1C1C1E.toInt() else Color.WHITE
    private val ink = if (dark) Color.WHITE else Color.BLACK
    private val gray = 0xFF8E8E93.toInt()
    private val line = if (dark) 0xFF38383A.toInt() else 0xFFE5E5EA.toInt()
    private val blue = if (dark) 0xFF0A84FF.toInt() else 0xFF007AFF.toInt()

    private fun setText(size: Float, weight: Int, color: Int, align: Paint.Align) {
        text.textSize = size
        text.fontVariationSettings = "'wght' $weight"
        text.color = color
        text.textAlign = align
    }

    private fun label(c: Canvas, s: String, x: Float, y: Float, size: Float, weight: Int, color: Int, align: Paint.Align = Paint.Align.CENTER) {
        setText(size, weight, color, align)
        c.drawText(s, x, y, text)
    }

    private fun box(c: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int) {
        paint.color = color
        c.drawRoundRect(l, t, r, b, radius, radius, paint)
    }

    override fun onDraw(c: Canvas) {
        val w = width / d
        val h = height / d
        val top = (rootWindowInsets?.systemWindowInsetTop ?: 0) / d
        val bottom = (rootWindowInsets?.systemWindowInsetBottom ?: 0) / d
        c.drawColor(back)
        c.save()
        c.scale(d, d)

        label(c, "تحديث البرنامج", w / 2, top + 44, 17f, 600, ink)

        // actions card, pinned to the bottom
        val hasLink = state != State.VERIFYING
        val actionsBottom = h - bottom - 24
        val actionsTop = actionsBottom - if (hasLink) 112 else 56

        // info card
        val infoTop = top + 72
        val body = changelog.lines().filter { it.isNotBlank() }
            .mapIndexed { i, s -> if (i == 0) s else "•  $s" }.joinToString("\n")
        setText(15f, 400, ink, Paint.Align.LEFT)
        val room = ((actionsTop - infoTop - 150) / 26).toInt().coerceIn(1, 12)
        val notes = StaticLayout.Builder.obtain(body, 0, body.length, text, (w - 72).toInt().coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.15f)
            .setMaxLines(room)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        box(c, 16f, infoTop, w - 16, infoTop + 112 + notes.height, 14f, card)

        // app icon (right side, Arabic layout)
        val icon = RectF(w - 92, infoTop + 16, w - 36, infoTop + 72)
        paint.shader = LinearGradient(icon.left, icon.top, icon.right, icon.bottom, 0xFF5AC8FA.toInt(), 0xFF0051D5.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(icon, 13f, 13f, paint)
        paint.shader = null
        label(c, "BH", icon.centerX(), icon.centerY() + 7, 20f, 700, Color.WHITE)
        label(c, "BY HIM $toVersion", w - 104, infoTop + 40, 17f, 600, ink, Paint.Align.RIGHT)
        label(c, "الإصدار الحالي $fromVersion", w - 104, infoTop + 64, 13f, 400, gray, Paint.Align.RIGHT)

        paint.color = line
        c.drawRect(36f, infoTop + 88, w - 16, infoTop + 89, paint)
        setText(15f, 400, ink, Paint.Align.LEFT)
        c.save()
        c.translate(36f, infoTop + 100)
        notes.draw(c)
        c.restore()

        box(c, 16f, actionsTop, w - 16, actionsBottom, 14f, card)
        val action = when (state) {
            State.AVAILABLE -> "حدّث دلوقتي"
            State.PERMISSION -> "افتح الإعدادات"
            State.READY -> "ثبّت دلوقتي"
            State.FAILED -> "جرّب تاني"
            State.DOWNLOADING -> "جاري التنزيل ${(progress * 100).roundToInt()}%"
            State.VERIFYING -> "بنتأكد من الملف…"
        }
        val busy = state == State.DOWNLOADING || state == State.VERIFYING
        primary.set(16f, actionsTop, w - 16, actionsTop + 56)
        if (pressed === primary && !busy) box(c, 16f, primary.top, w - 16, primary.bottom, 14f, line)
        label(c, action, w / 2, actionsTop + 34, 17f, 400, if (busy) gray else blue)
        if (state == State.DOWNLOADING) {
            // fills from right to left
            box(c, 36f, actionsTop + 46, w - 36, actionsTop + 50, 2f, line)
            box(c, w - 36 - (w - 72) * progress.coerceIn(0f, 1f), actionsTop + 46, w - 36, actionsTop + 50, 2f, blue)
        }

        secondary.setEmpty()
        if (hasLink) {
            secondary.set(16f, actionsTop + 56, w - 16, actionsBottom)
            if (pressed === secondary) box(c, 16f, secondary.top, w - 16, secondary.bottom, 14f, line)
            paint.color = line
            c.drawRect(36f, actionsTop + 56, w - 16, actionsTop + 57, paint)
            label(c, if (state == State.DOWNLOADING) "إلغاء" else "لاحقًا", w / 2, actionsTop + 90, 17f, 400, blue)
        }

        val note = when (state) {
            State.PERMISSION -> "اسمح لـ BY HIM يثبّت التطبيقات وارجع هنا."
            State.READY -> "بياناتك هتفضل زي ما هي."
            State.DOWNLOADING, State.FAILED -> detail
            else -> ""
        }
        if (note.isNotEmpty()) label(c, note, w / 2, actionsTop - 14, 13f, 400, gray)
        c.restore()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.x / d
        val y = e.y / d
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
