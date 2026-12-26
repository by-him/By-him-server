package com.byhim.app

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

/** Full-screen update experience. UpdateManager sets the state; taps come back through callbacks. */
class UpdateView(context: Context) : View(context) {
    enum class State { AVAILABLE, DOWNLOADING, VERIFYING, PERMISSION, READY, FAILED }

    var onPrimary: () -> Unit = {}
    var onSecondary: () -> Unit = {}
    var state = State.AVAILABLE
        set(v) { field = v; changed = SystemClock.uptimeMillis(); invalidate() }
    var progress = 0f
    var detail = ""
    var fromVersion = ""
    var toVersion = ""
    var changelog = ""

    private val d = resources.displayMetrics.density
    private val face = resources.getFont(R.font.readex)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face }
    private val born = SystemClock.uptimeMillis()
    private var changed = born
    private var shown = 0f
    private val primary = RectF()
    private val secondary = RectF()
    private var pressed: RectF? = null
    private val wave = Path()
    private val clip = Path()

    private val blue = 0xFF1A73FF.toInt()
    private val sky = 0xFF5B93FF.toInt()
    private val green = 0xFF34E0A1.toInt()
    private val red = 0xFFFF4A2E.toInt()

    private fun alpha(c: Int, a: Float) = (c and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)
    private fun ease(t: Float) = 1 - (1 - t.coerceIn(0f, 1f)).pow(3)

    private fun label(c: Canvas, s: String, x: Float, y: Float, size: Float, weight: Int, color: Int) {
        text.textSize = size
        text.fontVariationSettings = "'wght' $weight"
        text.color = color
        text.textAlign = Paint.Align.CENTER
        c.drawText(s, x, y, text)
    }

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        val time = (now - born) / 1000f
        val enter = ease(time / .7f)
        val swap = ease((now - changed) / 400f)
        val w = width / d
        val h = height / d
        val top = (rootWindowInsets?.systemWindowInsetTop ?: 0) / d
        val bottom = (rootWindowInsets?.systemWindowInsetBottom ?: 0) / d
        shown += (progress - shown) * .12f

        val accent = when (state) {
            State.READY -> green
            State.FAILED -> red
            else -> blue
        }
        c.drawColor(0xFF03040A.toInt())
        c.save()
        c.scale(d, d)

        val cx = w / 2
        val panelTop = h - bottom - 330
        val cy = (top + panelTop) / 2 - 22
        val r = min(w * .25f, (panelTop - top) * .25f)

        paint.color = Color.WHITE
        paint.shader = RadialGradient(cx, cy, w * .95f, alpha(accent, .55f * enter), 0, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // orbiting particles
        for (k in 0 until 46) {
            val speed = if (state == State.DOWNLOADING) 1.1f else .28f
            val a = k * 2.399f + time * speed * (if (k % 2 == 0) 1f else -.6f)
            val rr = r * (1.22f + (k % 7) * .11f) + sin(time * 1.7f + k) * 4
            paint.color = alpha(if (k % 3 == 0) accent else Color.WHITE, (.2f + .5f * abs(sin(time + k))) * enter)
            c.drawCircle(cx + cos(a) * rr, cy + sin(a) * rr, 1f + (k % 3) * .6f, paint)
        }

        // glass orb with liquid that rises with the download
        val orb = r * (.85f + .15f * enter)
        paint.color = alpha(Color.WHITE, .06f)
        c.drawCircle(cx, cy, orb, paint)
        val level = when (state) {
            State.AVAILABLE -> .34f
            State.DOWNLOADING -> shown
            State.FAILED -> .2f
            else -> 1.1f
        }
        clip.reset()
        clip.addCircle(cx, cy, orb - 5, Path.Direction.CW)
        c.save()
        c.clipPath(clip)
        for (layer in 0..1) {
            val base = cy + orb - level * orb * 2
            wave.reset()
            wave.moveTo(cx - orb, cy + orb)
            var x = -orb
            while (x <= orb + 4) {
                wave.lineTo(cx + x, base + sin(x / orb * 3.6f + time * (2.4f - layer) + layer * 2) * 6)
                x += 4
            }
            wave.lineTo(cx + orb, cy + orb)
            wave.close()
            paint.color = alpha(accent, if (layer == 0) .45f else .85f)
            c.drawPath(wave, paint)
        }
        c.restore()

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = 3f
        paint.color = alpha(Color.WHITE, .14f)
        c.drawCircle(cx, cy, orb + 7, paint)
        paint.color = alpha(Color.WHITE, .9f)
        val ring = RectF(cx - orb - 7, cy - orb - 7, cx + orb + 7, cy + orb + 7)
        when (state) {
            State.DOWNLOADING -> c.drawArc(ring, -90f, 360 * shown, false, paint)
            State.VERIFYING -> c.drawArc(ring, time * 280 % 360, 90f, false, paint)
            else -> c.drawArc(ring, time * 50 % 360, 40f, false, paint)
        }

        // icon / percentage
        paint.strokeWidth = 7f
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = Color.WHITE
        val s = orb * .3f
        val icon = Path()
        when (state) {
            State.AVAILABLE, State.PERMISSION -> {
                val bob = sin(time * 3) * 4
                icon.moveTo(cx, cy - s + bob); icon.lineTo(cx, cy + s + bob)
                icon.moveTo(cx - s * .7f, cy + s * .3f + bob); icon.lineTo(cx, cy + s + bob)
                icon.lineTo(cx + s * .7f, cy + s * .3f + bob)
            }
            State.READY -> {
                icon.moveTo(cx - s, cy); icon.lineTo(cx - s * .25f, cy + s * .7f); icon.lineTo(cx + s, cy - s * .6f)
            }
            State.FAILED -> {
                icon.moveTo(cx, cy - s); icon.lineTo(cx, cy + s * .25f)
                icon.moveTo(cx, cy + s * .85f); icon.lineTo(cx, cy + s * .87f)
            }
            else -> {}
        }
        c.drawPath(icon, paint)
        paint.style = Paint.Style.FILL
        if (state == State.DOWNLOADING || state == State.VERIFYING) {
            val pct = if (state == State.VERIFYING) "✓" else "${(shown * 100).roundToInt()}%"
            label(c, pct, cx, cy + orb * .14f, orb * .4f, 700, Color.WHITE)
        }

        label(c, "BY HIM", cx, top + 42, 15f, 700, alpha(Color.WHITE, .8f * enter))
        label(c, "$fromVersion  →  $toVersion", cx, cy + orb + 56, 13f, 500, alpha(Color.WHITE, .65f * enter))

        val title = when (state) {
            State.AVAILABLE -> "نسخة أجمد وصلت"
            State.DOWNLOADING -> "بننزّل التحديث"
            State.VERIFYING -> "بنتأكد من الملف"
            State.PERMISSION -> "خطوة أخيرة"
            State.READY -> "التحديث جاهز"
            State.FAILED -> "حصلت مشكلة"
        }
        val body = when (state) {
            State.AVAILABLE -> changelog
            State.PERMISSION -> "اسمح لـ BY HIM يثبّت التطبيقات، وارجع هنا وهنكمل لوحدنا."
            State.READY -> "دوس تثبيت، وبياناتك هتفضل زي ما هي."
            else -> detail
        }

        // bottom panel
        c.translate(0f, (1 - enter) * 60)
        paint.color = alpha(Color.WHITE, .07f)
        c.drawRoundRect(14f, panelTop, w - 14, h - bottom - 14, 30f, 30f, paint)
        label(c, title, cx, panelTop + 48, 26f, 700, alpha(Color.WHITE, swap))

        text.textSize = 14f
        text.fontVariationSettings = "'wght' 400"
        text.color = alpha(Color.WHITE, .72f * swap)
        text.textAlign = Paint.Align.LEFT
        val layout = StaticLayout.Builder.obtain(body, 0, body.length, text, (w - 76).toInt().coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(4)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .setLineSpacing(0f, 1.3f)
            .build()
        c.save()
        c.translate(38f, panelTop + 70)
        layout.draw(c)
        c.restore()

        val action = when (state) {
            State.AVAILABLE -> "حدّث دلوقتي"
            State.PERMISSION -> "فتح الإعدادات"
            State.READY -> "تثبيت"
            State.FAILED -> "جرّب تاني"
            else -> null
        }
        val link = when (state) {
            State.DOWNLOADING -> "إلغاء"
            State.VERIFYING -> null
            else -> "لاحقًا"
        }
        primary.setEmpty()
        secondary.setEmpty()
        val by = h - bottom - 112
        if (action != null) {
            primary.set(34f, by, w - 34, by + 54)
            val inset = if (pressed === primary) 3f else 0f
            paint.color = if (state == State.READY) 0xFF0C9A70.toInt() else if (state == State.FAILED) red else blue
            paint.setShadowLayer(18f, 0f, 6f, alpha(accent, .6f))
            c.drawRoundRect(34f + inset, by + inset, w - 34 - inset, by + 54 - inset, 27f, 27f, paint)
            paint.clearShadowLayer()
            label(c, action, cx, by + 33, 16f, 600, Color.WHITE)
        } else {
            paint.color = alpha(Color.WHITE, .12f)
            c.drawRoundRect(34f, by + 24, w - 34, by + 30, 3f, 3f, paint)
            paint.color = Color.WHITE
            paint.shader = LinearGradient(34f, 0f, w - 34, 0f, sky, Color.WHITE, Shader.TileMode.CLAMP)
            val run = (w - 68) * if (state == State.VERIFYING) 1f else shown
            c.drawRoundRect(w - 34 - run, by + 24, w - 34, by + 30, 3f, 3f, paint)
            paint.shader = null
        }
        if (link != null) {
            secondary.set(cx - 70, by + 58, cx + 70, by + 98)
            label(c, link, cx, by + 84, 14f, 500, alpha(Color.WHITE, .6f))
        }
        c.restore()
        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.x / d
        val y = e.y / d
        val hit = when {
            primary.contains(x, y) -> primary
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
