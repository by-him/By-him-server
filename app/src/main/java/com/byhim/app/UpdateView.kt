package com.byhim.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.graphics.*
import android.os.SystemClock
import android.text.StaticLayout
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

/** A small "new update" message, then a full screen with a tall glass number behind a front layer (depth effect). */
class UpdateView(context: Context) : View(context), SensorEventListener {
    enum class State { AVAILABLE, CHECKING, DOWNLOADING, VERIFYING, PERMISSION, READY, INSTALLING, FAILED }

    var required = false
    var onPrimary: () -> Unit = {}
    /** True while the full screen hides everything behind it, so that can stop drawing. */
    var onCovered: (Boolean) -> Unit = {}
    private var covering = false
    var onSecondary: () -> Unit = {}
    var state = State.AVAILABLE
        set(v) { field = v; invalidate() }
    var fraction = 0f
    var detail = ""
    var toVersion = ""
    var changelog = ""
    /** Set on the first launch after installing: the old number melts into the new one. */
    var from: String? = null

    private val d = resources.displayMetrics.density
    private val face = resources.getFont(R.font.readex)
    private val born = SystemClock.uptimeMillis()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val main = RectF()
    private val other = RectF()
    private val list = RectF()
    private var openedAt = 0L
    private var closing = false
    private var pressed: RectF? = null
    private var tiltX = 0f
    private var tiltY = 0f
    private val sensors = context.getSystemService(SensorManager::class.java)
    private var scroll = 0f
    private var maxScroll = 0f
    private var lastY = 0f

    private fun type(size: Float, weight: Int, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).also {
        it.typeface = face; it.fontVariationSettings = "'wght' $weight"
        it.textSize = size * d; it.color = color; it.textAlign = Paint.Align.CENTER
    }

    private fun wave(c: Canvas, left: Float, right: Float, y: Float, bottom: Float, amp: Float, t: Float, color: Int) {
        val path = Path().apply { moveTo(left, bottom) }
        for (k in 0..40) {
            val x = left + (right - left) * k / 40
            path.lineTo(x, y + amp * sin(k / 40f * 9f + t))
        }
        path.lineTo(right, bottom); path.close()
        p.color = color; c.drawPath(path, p)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        sensors.unregisterListener(this)
        if (visibility != VISIBLE) return
        sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    override fun onDetachedFromWindow() {
        sensors.unregisterListener(this)
        cover(false)
        super.onDetachedFromWindow()
    }

    override fun onSensorChanged(e: SensorEvent) {
        tiltX += ((-e.values[0] / 9.8f).coerceIn(-1f, 1f) - tiltX) * .08f
        tiltY += (((e.values[1] - 6f) / 9.8f).coerceIn(-1f, 1f) - tiltY) * .08f
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    /** A notification tap skips the small message. */
    fun openNow() {
        if (openedAt == 0L) openedAt = SystemClock.uptimeMillis()
        invalidate()
    }

    private fun ease(t: Float) = 1 - (1 - t.coerceIn(0f, 1f)).pow(3)
    private fun spring(t: Float): Float { val u = t.coerceIn(0f, 1f) - 1; return 1 + 2.7f * u * u * u + 1.7f * u * u }

    private fun notes(): String = runCatching {
        if (!changelog.startsWith("{")) return@runCatching changelog.split('\n', '|').filter { it.isNotBlank() }.joinToString("\n")
        val j = org.json.JSONObject(changelog)
        val a = j.getJSONArray("items")
        (listOf(j.optString("title")) + List(a.length()) { "• " + a.getJSONObject(it).optString("title") }).joinToString("\n")
    }.getOrDefault(changelog)

    /** Glass digits that fill with liquid; [mid] is the vertical centre. */
    private fun number(c: Canvas, s: String, mid: Float, alpha: Float, level: Float, t: Float) {
        if (alpha <= 0f) return
        val tp = type(100f, 800, Color.WHITE)
        val ink = Rect(); tp.getTextBounds(s, 0, s.length, ink)
        tp.textSize *= min(width * .74f / max(1, ink.width()), height * .27f / (1.3f * max(1, ink.height())))
        val path = Path(); val box = RectF()
        tp.getTextPath(s, 0, s.length, width / 2f, 0f, path)
        path.op(Path(), Path.Op.UNION) // the variable font has overlapping outlines
        path.computeBounds(box, true)
        val m = Matrix()
        m.postScale(1f, 1.3f, 0f, box.centerY())
        m.postTranslate(tiltX * 6 * d, mid - box.centerY() + tiltY * 4 * d)
        path.transform(m); path.computeBounds(box, true)
        val a = (alpha.coerceIn(0f, 1f) * 255).toInt()
        c.save(); c.clipPath(path)
        p.color = Color.argb(a * 16 / 100, 255, 255, 255); c.drawRect(box, p)
        val amp = 6 * d
        val y = box.bottom + amp - (box.height() + amp * 2) * level
        p.shader = LinearGradient(0f, box.top, 0f, box.bottom, Color.WHITE, 0xFF5FE8BA.toInt(), Shader.TileMode.CLAMP)
        val liquid = Path().apply { moveTo(box.left, box.bottom) }
        for (k in 0..40) liquid.lineTo(box.left + box.width() * k / 40, y + amp * sin(k / 40f * 8f + t * 3f))
        liquid.lineTo(box.right, box.bottom); liquid.close()
        p.alpha = a; c.drawPath(liquid, p); p.shader = null
        c.restore()
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f * d; p.color = Color.argb(a * 6 / 10, 255, 255, 255)
        c.drawPath(path, p); p.style = Paint.Style.FILL
    }

    private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        p.color = Color.BLACK
        p.shader = RadialGradient(x, y, r, color, color and 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, p); p.shader = null
    }

    private fun button(c: Canvas, r: RectF, label: String, filled: Boolean, a: Float) {
        c.save()
        if (pressed === r) c.scale(.96f, .96f, r.centerX(), r.centerY())
        p.color = Color.argb(((if (filled) 255 else 34) * a).toInt(), if (filled) 47 else 255, if (filled) 211 else 255, if (filled) 160 else 255)
        c.drawRoundRect(r, r.height() / 2, r.height() / 2, p)
        val tp = type(16f, 700, if (filled) 0xFF042018.toInt() else Color.WHITE); tp.alpha = (255 * a).toInt()
        c.drawText(label, r.centerX(), r.centerY() + 6 * d, tp)
        c.restore()
    }

    private fun text(c: Canvas, s: String, y: Float, size: Float, weight: Int, color: Int, a: Float) {
        val tp = type(size, weight, color); tp.alpha = (tp.alpha * a.coerceIn(0f, 1f)).toInt()
        val max = width - 48 * d
        val line = android.text.TextUtils.ellipsize(s, tp, max, android.text.TextUtils.TruncateAt.END)
        c.drawText(line.toString(), width / 2f, y + (1 - a.coerceIn(0f, 1f)) * 18 * d, tp)
    }

    private fun message(c: Canvas, t: Float) {
        val w = width.toFloat(); val h = height.toFloat()
        val s = spring(t / .55f)
        c.drawColor(Color.argb((170 * ease(t / .3f)).toInt(), 0, 0, 0))
        val card = RectF(28 * d, h / 2 - 130 * d, w - 28 * d, h / 2 + 130 * d)
        c.save(); c.translate(0f, (1 - s) * 90 * d)
        p.color = 0xF21B2422.toInt(); c.drawRoundRect(card, 34 * d, 34 * d, p)
        val iy = card.top + 52 * d + sin(t * 3f) * 4 * d
        p.color = 0xFF2FD3A0.toInt(); p.strokeWidth = 4 * d; p.strokeCap = Paint.Cap.ROUND
        c.drawLine(w / 2, iy - 16 * d, w / 2, iy + 14 * d, p)
        c.drawLine(w / 2 - 11 * d, iy + 4 * d, w / 2, iy + 15 * d, p)
        c.drawLine(w / 2 + 11 * d, iy + 4 * d, w / 2, iy + 15 * d, p)
        text(c, "فيه تحديث جديد", card.top + 116 * d, 21f, 700, Color.WHITE, ease((t - .15f) / .4f))
        main.set(card.left + 20 * d, card.bottom - 112 * d, card.right - 20 * d, card.bottom - 62 * d)
        if (required) other.setEmpty() else other.set(main.left, card.bottom - 54 * d, main.right, card.bottom - 12 * d)
        button(c, main, "حدّث", true, 1f)
        if (!required) button(c, other, "بعدين", false, 1f)
        c.restore()
    }

    private fun screen(c: Canvas, t: Float, age: Float) {
        val w = width.toFloat(); val h = height.toFloat()
        val open = ease(age / .6f)
        c.save()
        if (open < 1f) c.clipPath(Path().apply { addCircle(w / 2, h / 2, hypot(w, h) / 2 * open, Path.Direction.CW) })
        c.drawColor(0xFF04100C.toInt())
        glow(c, w * (.2f + .08f * sin(t * .6f)), h * .18f, w * .9f, 0x8814916A.toInt())
        glow(c, w * (.85f + .06f * cos(t * .5f)), h * .36f, w * .7f, 0x662BC4C4)

        val old = from
        val m = ease((age - .9f) / 1.2f)
        val mid = h * .285f
        val rise = spring((age - .1f) / .8f)
        val level = if (old != null) m else when (state) {
            State.DOWNLOADING -> .04f + .96f * fraction
            State.AVAILABLE -> .38f
            else -> 1f
        }
        if (old != null && m < 1f) number(c, old, mid + m * h * .2f, 1 - m, 1f, t)
        number(c, toVersion, mid + (1 - rise) * h * .2f, if (old != null) m else ease((age - .1f) / .4f), level, t)

        // the glass sheet sits in front of the digits (depth)
        val sheet = h * .435f + (1 - spring((age - .2f) / .7f)) * h * .6f - tiltY * 4 * d
        val panel = RectF(10 * d, sheet, w - 10 * d, h + 40 * d)
        p.color = 0xE60E1C18.toInt(); c.drawRoundRect(panel, 36 * d, 36 * d, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = d; p.color = 0x33FFFFFF
        c.drawRoundRect(panel, 36 * d, 36 * d, p); p.style = Paint.Style.FILL

        val title = if (old != null) "اتحدّثت خلاص" else when (state) {
            State.AVAILABLE -> "تحديث جديد"
            State.CHECKING -> "ثواني…"
            State.DOWNLOADING -> "بنحمّل التحديث"
            State.VERIFYING -> "بنتأكد من الملف"
            State.PERMISSION -> "محتاجين إذن التثبيت"
            State.READY -> "جاهز للتثبيت"
            State.INSTALLING -> "بنثبّت"
            State.FAILED -> "التحميل وقف"
        }
        val shown = ease((age - .35f) / .5f)
        text(c, "BY HIM", h * .085f, 14f, 700, 0xB3FFFFFF.toInt(), shown)
        text(c, title, sheet + 46 * d, 24f, 800, Color.WHITE, shown)
        val status = when (state) {
            State.DOWNLOADING -> "${(fraction * 100).toInt()}%"
            State.FAILED -> detail
            else -> ""
        }
        if (old == null) text(c, status, sheet + 74 * d, 15f, 700, 0xFF7CF0C8.toInt(), shown)

        val buttons = if (old != null || required || state == State.DOWNLOADING) 1 else 2
        val bottom = h - (rootWindowInsets?.systemWindowInsetBottom ?: 0) - 14 * d
        other.set(28 * d, bottom - 44 * d, w - 28 * d, bottom)
        main.set(28 * d, bottom - 104 * d, w - 28 * d, bottom - 52 * d)
        if (buttons == 1) { main.offset(0f, 52 * d); other.setEmpty() }

        list.set(32 * d, sheet + 92 * d, w - 32 * d, main.top - 14 * d)
        val tp = type(15f, 500, 0xFFC9E2D9.toInt()).apply { textAlign = Paint.Align.LEFT; alpha = (255 * shown).toInt() }
        val notes = notes()
        val layout = StaticLayout.Builder.obtain(notes, 0, notes.length, tp, list.width().toInt())
            .setAlignment(android.text.Layout.Alignment.ALIGN_CENTER).setLineSpacing(5 * d, 1f).build()
        maxScroll = max(0f, layout.height - list.height())
        c.save(); c.clipRect(list); c.translate(list.left, list.top - scroll); layout.draw(c); c.restore()

        val label = if (old != null) "تمام" else when (state) {
            State.AVAILABLE -> "حمّل دلوقتي"
            State.DOWNLOADING -> "إلغاء"
            State.PERMISSION -> "افتح الإعدادات"
            State.READY -> "ثبّت"
            State.FAILED -> "جرّب تاني"
            else -> ""
        }
        val fade = ease((age - .5f) / .4f)
        if (label.isNotEmpty()) button(c, main, label, state != State.DOWNLOADING, fade) else main.setEmpty()
        if (buttons == 2) button(c, other, "بعدين", false, fade)
        c.restore()
    }

    private val busy get() = state == State.CHECKING || state == State.VERIFYING || state == State.INSTALLING

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        val t = (now - born) / 1000f
        if (openedAt == 0L && (from != null || state != State.AVAILABLE)) openedAt = now
        val age = if (openedAt == 0L) -1f else (now - openedAt) / 1000f
        if (age < .65f && from == null) message(c, t)
        if (age >= 0f) screen(c, t, age)
        if (age >= .65f && !covering && !closing) cover(true)
        postInvalidateOnAnimation()
    }

    private fun cover(on: Boolean) {
        if (covering == on) return
        covering = on
        onCovered(on)
    }

    private fun close() {
        if (closing) return
        closing = true
        cover(false) // the page behind shows through the fade
        animate().alpha(0f).translationY(40 * d).setDuration(220).withEndAction {
            onSecondary()
            // if the manager kept the screen (forced update), show it again
            closing = false; alpha = 1f; translationY = 0f
        }.start()
    }

    private fun hit(x: Float, y: Float) = when {
        main.contains(x, y) -> main
        other.contains(x, y) -> other
        else -> null
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lastY = e.y; pressed = hit(e.x, e.y) }
            MotionEvent.ACTION_MOVE -> {
                if (pressed != null && hit(e.x, e.y) !== pressed) pressed = null
                if (openedAt != 0L && list.contains(e.x, e.y)) { scroll = (scroll + lastY - e.y).coerceIn(0f, maxScroll); lastY = e.y }
            }
            MotionEvent.ACTION_UP -> {
                val r = pressed; pressed = null
                when {
                    r === other -> close()
                    r !== main -> {}
                    openedAt == 0L -> openedAt = SystemClock.uptimeMillis()
                    from != null -> close()
                    state == State.DOWNLOADING -> onSecondary()
                    !busy -> onPrimary()
                }
            }
            MotionEvent.ACTION_CANCEL -> pressed = null
        }
        return true
    }
}
