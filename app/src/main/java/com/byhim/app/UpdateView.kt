package com.byhim.app

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import kotlin.math.*
import kotlin.random.Random

/** Update screen in the intro's style: the new version number drawn in dots that light up with the download. */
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

    private class Dot(val x: Float, val y: Float, val r: Float, val pale: Boolean, val phase: Float)

    private val d = resources.displayMetrics.density
    private val face = resources.getFont(R.font.readex)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face }
    private val green = 0xFF0B8A69.toInt()
    private val pale = 0xFFB9C8F2.toInt()
    private val primary = RectF()
    private val secondary = RectF()
    private var pressed: RectF? = null
    private var dots = emptyList<Dot>()
    private var dotsTop = 0f
    private var dotsBottom = 0f
    private var back: Shader? = null
    private var glow: Shader? = null
    private val born = SystemClock.uptimeMillis()

    override fun onSizeChanged(nw: Int, nh: Int, ow: Int, oh: Int) {
        val w = nw / d
        val h = nh / d
        back = LinearGradient(0f, 0f, 0f, h,
            intArrayOf(0xFF19C39A.toInt(), 0xFF0B8A69.toInt(), 0xFF0E1A2B.toInt(), Color.BLACK),
            floatArrayOf(0f, .25f, .5f, .74f), Shader.TileMode.CLAMP)
        glow = RadialGradient(w * .95f, h * .08f, w * .62f, 0x66D2FFF0, 0x00D2FFF0, Shader.TileMode.CLAMP)
        dots = build(w.toInt(), (h * .46f).toInt())
    }

    /** Turns the last part of the version name (0.48 -> 48) into dots. */
    private fun build(bw: Int, bh: Int): List<Dot> {
        if (bw <= 0 || bh <= 0) return emptyList()
        val number = toVersion.substringAfterLast('.').ifEmpty { "★" }
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = face; fontVariationSettings = "'wght' 700"
            color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = bh * .72f
        }
        val width = p.measureText(number)
        if (width > bw * .8f) p.textSize *= bw * .8f / width
        Canvas(bmp).drawText(number, bw / 2f, bh * .5f + p.textSize * .36f, p)
        val px = IntArray(bw * bh)
        bmp.getPixels(px, 0, bw, 0, 0, bw, bh)
        bmp.recycle()
        val random = Random(4)
        val found = ArrayList<Dot>()
        for (y in 0 until bh step 5) for (x in 0 until bw step 5) {
            if (px[y * bw + x] ushr 24 <= 128) continue
            found.add(Dot(x + random.nextFloat() * 4 - 2, y + 40 + random.nextFloat() * 4 - 2,
                1.2f + random.nextInt(3) * .45f, random.nextInt(3) == 0, random.nextFloat() * 6.3f))
        }
        dotsTop = found.minOfOrNull { it.y } ?: 0f
        dotsBottom = found.maxOfOrNull { it.y } ?: 0f
        return found
    }

    private fun label(c: Canvas, s: String, x: Float, y: Float, size: Float, weight: Int, color: Int, align: Paint.Align) {
        text.textSize = size
        text.fontVariationSettings = "'wght' $weight"
        text.color = color
        text.textAlign = align
        c.drawText(s, x, y, text)
    }

    private fun box(c: Canvas, r: RectF, color: Int) {
        paint.shader = null
        paint.color = color
        c.drawRoundRect(r, r.height() / 2, r.height() / 2, paint)
    }

    override fun onDraw(c: Canvas) {
        val w = width / d
        val h = height / d
        val bottom = (rootWindowInsets?.systemWindowInsetBottom ?: 0) / d
        val now = SystemClock.uptimeMillis()
        val busy = state == State.DOWNLOADING || state == State.VERIFYING
        c.drawColor(Color.BLACK)
        c.save()
        c.scale(d, d)
        paint.color = Color.BLACK
        paint.shader = back
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = glow
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // dots: all lit before the download, then they light up from the bottom
        val litFrom = when (state) {
            State.DOWNLOADING -> dotsBottom - (dotsBottom - dotsTop) * progress.coerceIn(0f, 1f)
            else -> dotsTop - 1
        }
        val clock = (now - born) % 1_000_000
        for (dot in dots) {
            val x = dot.x + sin(clock / 700f + dot.phase) * 1.3f
            val y = dot.y + cos(clock / 800f + dot.phase) * 1.3f
            paint.color = if (dot.pale) pale else 0xFFE4ECFF.toInt()
            paint.alpha = if (dot.y >= litFrom) 255 else 60
            c.drawCircle(x, y, dot.r, paint)
        }

        // everything below is laid out from the bottom up
        val right = w - 42
        val chipBottom = h - bottom - 20
        val buttonBottom = if (state == State.VERIFYING) chipBottom else chipBottom - 52
        primary.set(24f, buttonBottom - 54, w - 24, buttonBottom)

        val body = changelog.lines().filter { it.isNotBlank() }.joinToString("\n")
        text.textSize = 14f
        text.fontVariationSettings = "'wght' 400"
        text.color = 0xFFE6E9F5.toInt()
        text.textAlign = Paint.Align.LEFT
        val notes = StaticLayout.Builder.obtain(body, 0, body.length, text, (w - 66).toInt().coerceAtLeast(1))
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setLineSpacing(0f, 1.2f)
            .setMaxLines(4)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        val notesTop = primary.top - 44 - notes.height
        c.save(); c.translate(24f, notesTop); notes.draw(c); c.restore()

        val titleY = notesTop - 16
        label(c, "الإصدار", right, titleY, 28f, 400, Color.WHITE, Paint.Align.RIGHT)
        val first = text.measureText("الإصدار ")
        label(c, "الجديد", right - first, titleY, 28f, 700, pale, Paint.Align.RIGHT)

        // side line from the title to the last line, and the short one beside BY HIM
        paint.color = Color.WHITE
        c.drawRoundRect(w - 27, titleY - 25, w - 24, notesTop + notes.height, 1.5f, 1.5f, paint)
        c.drawRoundRect(w - 27, titleY - 53, w - 24, titleY - 41, 1.5f, 1.5f, paint)
        text.letterSpacing = .28f
        label(c, "BY HIM", right, titleY - 42, 14f, 600, Color.WHITE, Paint.Align.RIGHT)
        text.letterSpacing = 0f

        val note = when (state) {
            State.PERMISSION -> "اسمح لـ BY HIM يثبّت التطبيقات وارجع هنا."
            State.READY -> "بياناتك هتفضل زي ما هي."
            State.DOWNLOADING, State.FAILED -> detail
            else -> "من $fromVersion إلى $toVersion"
        }
        label(c, note, w / 2, primary.top - 14, 12.5f, 400, 0xFFB9C4C0.toInt(), Paint.Align.CENTER)

        // main button, fills right to left
        box(c, primary, if (pressed === primary && !busy) 0xFF2A2C34.toInt() else 0xFF1B1C22.toInt())
        if (state == State.DOWNLOADING) {
            c.save()
            c.clipRect(primary.right - primary.width() * progress.coerceIn(0f, 1f), primary.top, primary.right, primary.bottom)
            box(c, primary, green)
            c.restore()
        }
        val action = when (state) {
            State.AVAILABLE -> "حدّث دلوقتي"
            State.PERMISSION -> "افتح الإعدادات"
            State.READY -> "ثبّت دلوقتي"
            State.FAILED -> "جرّب تاني"
            State.DOWNLOADING -> "جاري التنزيل ${(progress * 100).roundToInt()}%"
            State.VERIFYING -> "بنتأكد من الملف…"
        }
        label(c, action, w / 2, primary.centerY() + 5, 15f, 600, Color.WHITE, Paint.Align.CENTER)

        secondary.setEmpty()
        if (state != State.VERIFYING) {
            secondary.set(w - 112, chipBottom - 40, w - 24, chipBottom)
            box(c, secondary, if (pressed === secondary) 0xFF2A2C34.toInt() else 0xFF17181D.toInt())
            label(c, if (state == State.DOWNLOADING) "إلغاء" else "لاحقًا",
                secondary.centerX(), secondary.centerY() + 5, 14f, 400, 0xFFC9CBD6.toInt(), Paint.Align.CENTER)
        }
        c.restore()

        // move the dots only while something is happening, to save battery
        if (busy || now - born < 6000) postInvalidateOnAnimation()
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
