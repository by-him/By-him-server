package com.byhim.app

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlin.math.*

data class CardData(
    val name: String, val grade: String = "", val code: String = "",
    val phone: String = "", val parent: String = ""
)

enum class Kind(val note: String, val title: String, val msg: String, val button: String) {
    NEW("كارنيه جديد", "كارنيهك الجديد جاهز", "كمّل بياناتك علشان تفعّله", "كمّل التسجيل"),
    OK("حساب موثّق", "تم التحقق", "بياناتك كلها مطابقة", "ادخل"),
    BAD("الكارنيه مرفوض", "الكارنيه ده مش صحيح", "امسح الكارنيه الأصلي أو كلّم الأستاذ", "امسح تاني"),
    OFF("ما قدرناش نتأكد", "مفيش اتصال", "افتح النت وجرّب تاني", "جرّب تاني"),
    STOP("الحساب موقوف مؤقتًا", "حسابك موقوف", "كلّم الأستاذ علشان يرجّعه", "تواصل مع الأستاذ")
}

/**
 * شاشة الدخول كلها: انتقال البيكسلات، JIN المتعجب، وبعدين حركة الكارنيه.
 * الحركة مرسومة على مقاس 360×760 وكل حالة محسوبة من الوقت.
 */
class CardStage(context: Context, private var from: Bitmap?) : View(context) {
    var onButton: (Kind) -> Unit = {}

    private var kind = Kind.NEW
    private var data = CardData("طالب جديد")
    private var ready = false
    private var startAt = 0L      // أول فريم للانتقال
    private var flowAt = 0L       // أول فريم لحركة الكارنيه
    private var note: String? = null
    private var buzzed = 0

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pixel = Paint()
    private val camera = Camera().apply { setLocation(0f, 0f, -12.5f) }
    private val matrix3d = Matrix()
    private val medium = resources.readex(500)
    private val bold = resources.readex(700)
    private val grain = BitmapShader(noise(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    private val qrBits = qr("BYHIM")
    private val jin = BitmapFactory.decodeResource(resources, R.drawable.jin_lamp,
        BitmapFactory.Options().apply { inScaled = false })
    private val cap = Path().apply {
        moveTo(50f, 8f); lineTo(98f, 32f); lineTo(50f, 56f); lineTo(2f, 32f); close()
        moveTo(20f, 50f); lineTo(46f, 63f); lineTo(46f, 94f); quadTo(28f, 88f, 20f, 76f); close()
        moveTo(80f, 50f); lineTo(54f, 63f); lineTo(54f, 94f); quadTo(72f, 88f, 80f, 76f); close()
    }
    private val soft = PathInterpolator(.6f, -.15f, .25f, 1.15f)
    private val zoomCurve = PathInterpolator(.7f, 0f, .2f, 1f)
    private val rollCurve = PathInterpolator(.3f, 0f, .15f, 1f)
    private val popCurve = PathInterpolator(.2f, 1.4f, .4f, 1f)
    private val sheetCurve = PathInterpolator(.2f, 1.15f, .3f, 1f)

    private var k = 1f; private var ox = 0f; private var oy = 0f
    private val button = RectF()

    /** يبدأ (أو يعيد) حركة الكارنيه بالنتيجة دي. */
    fun show(result: Kind, card: CardData) {
        kind = result; data = card; ready = true; note = null; flowAt = 0L; buzzed = 0
        invalidate()
    }

    fun say(text: String) { note = text; invalidate() }

    private fun seg(t: Long, at: Long, ms: Long) = ((t - at) / ms.toFloat()).coerceIn(0f, 1f)
    private fun mix(a: Float, b: Float, p: Float) = a + (b - a) * p

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        if (startAt == 0L) startAt = now
        val d = resources.displayMetrics.density
        k = minOf(width / 360f, height / 760f)
        ox = (width - 360 * k) / 2; oy = (height - 760 * k) / 2

        paint.style = Paint.Style.FILL; paint.color = Color.WHITE
        paint.shader = RadialGradient(width / 2f, height * .38f, maxOf(width * 1.1f, 300 * d),
            intArrayOf(0xFF242424.toInt(), 0xFF050505.toInt(), 0xFF050505.toInt()),
            floatArrayOf(0f, .7f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null

        val t = now - startAt
        c.save(); c.translate(ox, oy); c.scale(k, k)
        if (t >= INTRO && ready) {
            if (flowAt == 0L) flowAt = now
            flow(c, now - flowAt)
        }
        drawJin(c, t)
        c.restore()
        shatter(c, t)
        postInvalidateOnAnimation()
    }

    // ---------- الانتقال وJIN ----------

    /** الشاشة القديمة بتتكسر بيكسلات وتطير من النص. */
    private fun shatter(c: Canvas, t: Long) {
        val old = from ?: return
        if (t > SHATTER) { from = null; return }
        val size = old.width / 12
        if (size <= 0) return
        val cx = old.width / 2f; val cy = old.height / 2f
        val src = Rect(); val dst = RectF()
        var y = 0
        while (y < old.height) {
            var x = 0
            while (x < old.width) {
                val mx = x + size / 2f; val my = y + size / 2f
                // اللي قريب من النص بيطير الأول
                val delay = hypot(mx - cx, my - cy) / hypot(cx, cy) * 300
                val p = ((t - delay) / (SHATTER - 300f)).coerceIn(0f, 1f)
                val e = p * p
                val half = size / 2f * (1 - e)
                val px = mx + (mx - cx) * e * 1.8f
                val py = my + (my - cy) * e * 1.8f
                src.set(x, y, x + size, y + size)
                dst.set(px - half, py - half, px + half, py + half)
                pixel.alpha = (255 * (1 - e)).toInt()
                c.save(); c.rotate(e * 160 * (if ((x / size + y / size) % 2 == 0) 1 else -1), px, py)
                c.drawBitmap(old, src, dst, pixel)
                c.restore()
                x += size
            }
            y += size
        }
    }

    /** JIN ينط، يتفاجئ لمدة ثانية، وبعدين يختفي لتحت. */
    private fun drawJin(c: Canvas, t: Long) {
        if (t < 300 || t > INTRO + 250) return
        val u = 5f
        val inP = popCurve.getInterpolation(seg(t, 300, 500))
        val out = seg(t, INTRO - 150, 400)
        val surprised = t >= SURPRISE
        val since = (t - SURPRISE).coerceAtLeast(0L)
        val hop = if (surprised && since < 420) sin(since / 420f * PI.toFloat()) * 46 else 0f
        val shake = if (surprised && since < 600) sin(since / 22f) * 4 * (1 - since / 600f) else 0f
        val left = 180f - 10 * u + shake
        val top = 280f + (1 - inP) * 600 - hop + out * out * 620
        pixel.alpha = 255; pixel.isFilterBitmap = false
        c.drawBitmap(jin, null, RectF(left, top, left + 20 * u, top + 39 * u), pixel)
        fun dot(x: Int, y: Int, color: Int) {
            fill(color); c.drawRect(left + x * u, top + y * u, left + (x + 1) * u, top + (y + 1) * u, paint)
        }
        for (ex in intArrayOf(6, 11)) {
            if (surprised) for (i in 0..2) for (j in 0..3) {
                if (!(i == 1 && (j == 1 || j == 2))) dot(ex + i, 6 + j, PURPLE)
            } else for (i in 0..2) for (j in 0..1) dot(ex + i, 7 + j, PURPLE)
        }
        if (surprised) {
            if (buzzed == 0) { buzzed = 1; Buzz.tap(context) }
            val p = popCurve.getInterpolation(seg(t, SURPRISE, 300))
            c.save(); c.translate(left + 20 * u, top - 10); c.scale(p, p)
            fill(Color.WHITE); c.drawRoundRect(-6f, -66f, 48f, 0f, 14f, 14f, paint)
            text(c, "!", 21f, -16f, 44f, 0xFF2613BF.toInt(), Paint.Align.CENTER, bold)
            c.restore()
        }
    }

    // ---------- حركة الكارنيه ----------

    private fun flow(c: Canvas, t: Long) {
        val new = kind == Kind.NEW
        val flipAt = 1560L
        val zoomAt = flipAt + 1200
        val scanAt = zoomAt + 1150
        val backAt = scanAt + 2000
        val midAt = backAt + 900
        val dropAt = midAt + 2700
        val printAt = dropAt + 900
        val readAt = if (new) printAt + 1900 else midAt
        val sealAt = readAt + 700 + 4 * 420 + 500
        val doneAt = sealAt + 1500

        val enter = soft.getInterpolation(seg(t, 60, 1100))
        val flip = soft.getInterpolation(seg(t, flipAt, 1100))
        val zoom = zoomCurve.getInterpolation(seg(t, zoomAt, 1000)) -
            zoomCurve.getInterpolation(seg(t, backAt, 1000))
        val up = zoomCurve.getInterpolation(seg(t, doneAt, 1000))
        val dropping = new && t >= dropAt && t < printAt
        val printed = !new || t >= printAt
        val drop = if (dropping) soft.getInterpolation(seg(t, dropAt, 1100)) else 0f
        var alpha = seg(t, 60, 500)
        if (dropping) alpha = 1 - seg(t, dropAt, 500)
        val print = if (new && printed) seg(t, printAt, 1800) else 1f
        val shake = if (kind == Kind.BAD && t - sealAt in 0L..900L && (t - sealAt) / 150 % 2 == 1L) 10f else 0f

        // الكارنيه
        c.save()
        c.translate(180f + 216f * zoom + shake, 364f - 78f * zoom - 125f * up)
        c.scale(1 + zoom, 1 + zoom)
        c.translate(0f, (1 - enter) * 260 + drop * 420)
        val angle = flip * 180f
        val showBack = angle > 90f
        camera.save()
        camera.rotateZ((1 - enter) * 14f)
        camera.rotateX((1 - enter) * 60f)
        camera.rotateY(if (showBack) angle - 180f else angle)
        camera.getMatrix(matrix3d)
        camera.restore()
        c.concat(matrix3d)
        c.translate(-165f, -104f)
        val layer = c.saveLayerAlpha(-20f, -20f, 350f, 228f, (255 * alpha).toInt())
        if (showBack) {
            c.save()
            if (print < 1f) c.clipRect(0f, 0f, 330f, 208f * print)
            back(c, t, readAt, sealAt, printed && new)
            c.restore()
            if (print > 0f && print < 1f) {
                fill(Color.WHITE); paint.setShadowLayer(14f, 0f, 0f, Color.WHITE)
                c.drawRect(-8f, 208f * print - 1.5f, 338f, 208f * print + 1.5f, paint)
                paint.clearShadowLayer()
            }
            if (!new && t >= readAt && t < sealAt) drawBeam(c, t - readAt)
        } else front(c)
        c.restoreToCount(layer)
        c.restore()

        if (new && t >= midAt && t < dropAt + 400) drawSearch(c, t - midAt, seg(t, midAt, 400) - seg(t, dropAt, 400))
        if (t >= scanAt && t < backAt + 500) drawScan(c, t - scanAt, t - backAt)

        // الستارة
        val veil = seg(t, sealAt, 400) - seg(t, doneAt, 400)
        if (veil > 0f) { fill(Color.argb((187 * veil).toInt(), 0, 0, 0)); c.drawRect(-400f, -400f, 760f, 1200f, paint) }

        val caption = when {
            t < flipAt -> "بنجهز الكارنيه…"
            t < zoomAt -> ""
            t < scanAt -> "الكاميرا على الـ QR…"
            t < backAt -> "بنمسح الكود…"
            t < midAt -> ""
            new && t < dropAt -> "بندور على حسابك…"
            new && t < readAt -> "مفيش حساب… بنعملك كارنيه جديد"
            !new && t < sealAt -> "بنقرا البيانات…"
            else -> ""
        }
        if (caption.isNotEmpty()) text(c, caption, 180f, 695f, 15f, Color.WHITE, Paint.Align.CENTER, medium)

        if (t >= doneAt) drawSheet(c, sheetCurve.getInterpolation(seg(t, doneAt, 700))) else button.setEmpty()
        if (t >= sealAt) {
            if (buzzed < 2) { buzzed = 2; if (kind == Kind.OK) Buzz.done(context) else Buzz.tap(context) }
            drawSeal(c, t - sealAt, popCurve.getInterpolation(seg(t, doneAt, 550)))
        }
    }

    private fun drawSheet(c: Canvas, p: Float) {
        val bottom = (height - oy) / k
        val inset = (rootWindowInsets?.systemWindowInsetBottom ?: 0) / k
        val top = bottom - (230 + inset) * p
        val side = ox / k
        fill(0xFF1A1A1A.toInt())
        c.drawRoundRect(-side, top, 360 + side, bottom + 60, 30f, 30f, paint)
        fill(Color.WHITE); c.drawRect(22f - side, top, 338f + side, top + 2, paint)
        val title = if (kind == Kind.OK) "${kind.title} يا ${data.name.substringBefore(' ')}" else kind.title
        text(c, title, 180f, top + 74, 20f, Color.WHITE, Paint.Align.CENTER, bold)
        text(c, note ?: kind.msg, 180f, top + 98, 12f, 0xB3FFFFFF.toInt(), Paint.Align.CENTER)
        button.set(24f, top + 114, 336f, top + 164)
        fill(Color.WHITE); c.drawRoundRect(button, 16f, 16f, paint)
        text(c, kind.button, 180f, top + 145, 15f, 0xFF0B0B0B.toInt(), Paint.Align.CENTER, bold)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP && button.contains((e.x - ox) / k, (e.y - oy) / k)) {
            Buzz.tap(context); performClick(); onButton(kind)
        }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }

    // ---------- الرسم ----------

    private fun fill(color: Int) {
        paint.shader = null; paint.style = Paint.Style.FILL; paint.color = color
    }

    private fun glow(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, color: Int) {
        val shader = RadialGradient(0f, 0f, 1f, intArrayOf(color, color and 0x00FFFFFF, color and 0x00FFFFFF),
            floatArrayOf(0f, .7f, 1f), Shader.TileMode.CLAMP)
        shader.setLocalMatrix(Matrix().apply { setScale(rx, ry); postTranslate(x, y) })
        fill(Color.WHITE); paint.shader = shader
        c.drawRect(0f, 0f, 330f, 208f, paint)
        paint.shader = null
    }

    private fun base(c: Canvas, draw: () -> Unit) {
        c.save()
        c.clipPath(Path().apply { addRoundRect(0f, 0f, 330f, 208f, 18f, 18f, Path.Direction.CW) })
        c.drawColor(0xFF060606.toInt())
        draw()
        fill(Color.WHITE); paint.shader = grain
        c.drawRect(0f, 0f, 330f, 208f, paint)
        paint.shader = null
        c.restore()
    }

    private fun mark(c: Canvas, x: Float, y: Float, size: Float) {
        c.save(); c.translate(x, y); c.scale(size / 100f, size / 100f)
        fill(Color.WHITE); c.drawPath(cap, paint); c.restore()
    }

    private fun text(c: Canvas, t: String, x: Float, y: Float, size: Float, color: Int,
                     align: Paint.Align = Paint.Align.RIGHT, face: Typeface = medium) {
        fill(color); paint.textSize = size; paint.textAlign = align; paint.typeface = face
        c.drawText(t, x, y, paint)
    }

    private fun front(c: Canvas) {
        base(c) {
            glow(c, 231f, 125f, 198f, 166f, 0xFF6A6A6A.toInt())
            glow(c, 313f, 218f, 231f, 187f, 0xFFD8D8D8.toInt())
        }
        mark(c, 70f, 84f, 40f)
        text(c, "BY HIM", 120f, 116f, 34f, Color.WHITE, Paint.Align.LEFT, bold)
    }

    private fun back(c: Canvas, t: Long, readAt: Long, sealAt: Long, fresh: Boolean) {
        base(c) {
            glow(c, 82f, 94f, 181f, 166f, 0xFF4A4A4A.toInt())
            glow(c, 0f, 208f, 231f, 208f, 0xFFCFCFCF.toInt())
        }
        mark(c, 20f, 20f, 24f)
        text(c, "BY HIM", 52f, 37f, 13f, Color.WHITE, Paint.Align.LEFT, bold)

        fill(Color.WHITE); c.drawRoundRect(20f, 114f, 94f, 188f, 6f, 6f, paint)
        pixel.alpha = 255; pixel.isFilterBitmap = false
        c.drawBitmap(qrBits, null, RectF(24f, 118f, 90f, 184f), pixel)

        val known = t >= sealAt
        val name = if (known) data.name else if (fresh) "اسمك هنا" else "لحظة…"
        text(c, name, 310f, 82f, 19f, Color.WHITE, face = bold)
        if (known) text(c, kind.note, 310f, 102f, 10f, 0xFFBBBBBB.toInt())

        val full = kind == Kind.OK || kind == Kind.STOP
        val values = listOf(
            "الصف" to if (full) data.grade else "",
            "الكود" to if (full || kind == Kind.NEW) data.code else "",
            "الموبايل" to if (full) data.phone else "",
            "ولي الأمر" to if (full) data.parent else "")
        values.forEachIndexed { i, (label, value) ->
            val y = 125f + i * 20f
            val since = t - (readAt + 700 + (i + 1) * 420)
            if (value.isEmpty() || since < 0) {
                fill(0x2EFFFFFF); c.drawRoundRect(226f, y - 6, 310f, y - 1, 3f, 3f, paint)
                return@forEachIndexed
            }
            // الأرقام بتتلخبط لحظة قبل ما تثبت
            val shown = if (since > 450) value
                else value.map { if (it.isDigit()) ('0'..'9').random() else it }.joinToString("")
            text(c, shown, 310f, y, 11f, Color.WHITE)
            val w = paint.measureText(shown)
            text(c, label, 302f - w, y, 9f, 0xFF999999.toInt())
        }
    }

    private fun drawBeam(c: Canvas, t: Long) {
        if (t >= 2800) return
        var p = (t % 1400) / 1400f
        if (t >= 1400) p = 1 - p
        val x = -110f + p * p * (3 - 2 * p) * 440f
        c.save(); c.clipRect(0f, 0f, 330f, 208f)
        fill(Color.WHITE)
        paint.shader = LinearGradient(x, 0f, x + 100f, 0f, 0x00FFFFFF, 0x99FFFFFF.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(x, 0f, x + 100f, 208f, paint)
        fill(0x40FFFFFF)
        var g = 0f
        while (g < 208f) { c.drawRect(x + 40, g, x + 100, g + 1, paint); g += 9f }
        fill(Color.WHITE); paint.setShadowLayer(16f, 0f, 0f, Color.WHITE)
        c.drawRect(x + 99, 0f, x + 102, 208f, paint)
        paint.clearShadowLayer()
        c.restore()
    }

    private fun drawScan(c: Canvas, t: Long, leaving: Long) {
        val a = (t / 300f).coerceIn(0f, 1f) * (1 - (leaving / 500f).coerceIn(0f, 1f))
        val s = mix(1.35f, 1f, popCurve.getInterpolation((t / 500f).coerceIn(0f, 1f)))
        val white = Color.argb((255 * a).toInt(), 255, 255, 255)
        c.save(); c.translate(180f, 380f); c.scale(s, s)
        paint.shader = null; paint.style = Paint.Style.STROKE; paint.strokeWidth = 4f; paint.color = white
        for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) {
            c.drawPath(Path().apply {
                moveTo(sx * 98, sy * 56); lineTo(sx * 98, sy * 80)
                quadTo(sx * 98, sy * 98, sx * 80, sy * 98); lineTo(sx * 56, sy * 98)
            }, paint)
        }
        var p = (t % 1100) / 1100f
        if (t / 1100 % 2 == 1L) p = 1 - p
        val y = -100f + p * p * (3 - 2 * p) * 148f
        fill(white)
        paint.shader = LinearGradient(0f, y, 0f, y + 50, 0x00FFFFFF, Color.argb((128 * a).toInt(), 255, 255, 255), Shader.TileMode.CLAMP)
        c.drawRect(-92f, y, 92f, y + 50, paint)
        fill(white); c.drawRect(-92f, y + 50, 92f, y + 52, paint)
        c.restore()
    }

    /** سجل الطلاب بيجري ويقف على خانة فاضية. */
    private fun drawSearch(c: Canvas, t: Long, a: Float) {
        if (a <= 0f) return
        fill(Color.argb((190 * a).toInt(), 0, 0, 0)); c.drawRect(-400f, -400f, 760f, 1200f, paint)
        val scroll = 702f * rollCurve.getInterpolation((t / 2000f).coerceIn(0f, 1f))
        val widths = intArrayOf(120, 90, 140, 105, 130, 80, 115, 145, 95, 125, 100, 135, 85)
        c.save(); c.clipRect(40f, 245f, 320f, 483f)
        for (i in 0..13) {
            val top = 337f + i * 54f - scroll
            val edge = minOf(top + 23 - 245, 483 - (top + 23)) / 71f
            val fade = (255 * a * edge.coerceIn(0f, 1f)).toInt()
            if (fade <= 0) continue
            fill(Color.argb(fade, 34, 34, 34)); c.drawRoundRect(40f, top, 320f, top + 46, 14f, 14f, paint)
            if (i == 13) {
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f; paint.color = Color.argb(fade, 255, 255, 255)
                paint.pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
                c.drawRoundRect(40f, top, 320f, top + 46, 14f, 14f, paint)
                paint.pathEffect = null
                text(c, "مكانك لسه فاضي", 180f, top + 28, 14f, Color.argb(fade, 255, 255, 255), Paint.Align.CENTER, bold)
            } else {
                fill(Color.argb(fade / 5, 255, 255, 255))
                c.drawCircle(292f, top + 23, 14f, paint)
                c.drawRoundRect(266f - widths[i], top + 19, 266f, top + 27, 4f, 4f, paint)
            }
        }
        c.restore()
    }

    private fun drawSeal(c: Canvas, t: Long, badge: Float) {
        val p = popCurve.getInterpolation((t / 550f).coerceIn(0f, 1f))
        c.save()
        c.translate(180f, 364f + 166f * badge)
        val s = mix(2.4f, 1f, p) * mix(1f, .55f, badge) * (130f / 150f)
        c.scale(s, s)
        c.rotate(-30f * (1 - p))
        c.translate(-75f, -75f)
        val points = intArrayOf(75,4, 92,16, 113,13, 121,33, 141,42, 137,63, 148,81, 134,97, 136,118, 115,124,
            104,143, 84,137, 66,148, 50,134, 29,135, 23,115, 5,103, 12,83, 2,64, 17,49, 15,28, 36,23, 47,4, 67,12)
        val edge = Path()
        edge.moveTo(points[0].toFloat(), points[1].toFloat())
        for (i in 2 until points.size step 2) edge.lineTo(points[i].toFloat(), points[i + 1].toFloat())
        edge.close()
        fill(0xFF0D0D0D.toInt()); paint.setShadowLayer(16f, 0f, 0f, Color.WHITE); c.drawPath(edge, paint)
        paint.clearShadowLayer()
        paint.style = Paint.Style.STROKE; paint.color = Color.WHITE; paint.strokeWidth = 3f
        c.drawPath(edge, paint)
        val icon = Path().apply {
            when (kind) {
                Kind.OK -> { moveTo(42f, 77f); lineTo(66f, 101f); lineTo(110f, 52f) }
                Kind.BAD -> { moveTo(48f, 48f); lineTo(102f, 102f); moveTo(102f, 48f); lineTo(48f, 102f) }
                Kind.OFF -> { moveTo(75f, 42f); lineTo(75f, 84f); moveTo(75f, 104f); lineTo(75f, 106f) }
                Kind.STOP -> { moveTo(60f, 48f); lineTo(60f, 102f); moveTo(90f, 48f); lineTo(90f, 102f) }
                Kind.NEW -> { moveTo(75f, 45f); lineTo(75f, 105f); moveTo(45f, 75f); lineTo(105f, 75f) }
            }
        }
        // العلامة بترسم نفسها
        val drawn = ((t - 300) / 500f).coerceIn(0f, 1f)
        val measure = PathMeasure(icon, false)
        val part = Path()
        var lengths = 0
        do { lengths++ } while (measure.nextContour())
        measure.setPath(icon, false)
        var n = 0
        do {
            val local = (drawn * lengths - n).coerceIn(0f, 1f)
            if (local > 0f) measure.getSegment(0f, measure.length * local, part, true)
            n++
        } while (measure.nextContour())
        paint.strokeWidth = 9f; paint.strokeCap = Paint.Cap.ROUND; paint.strokeJoin = Paint.Join.ROUND
        c.drawPath(part, paint)
        paint.strokeCap = Paint.Cap.BUTT
        c.restore()
    }

    private fun qr(value: String): Bitmap {
        val hints = mapOf(EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.MARGIN to 0)
        val m = QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, 0, 0, hints)
        val b = Bitmap.createBitmap(m.width, m.height, Bitmap.Config.ARGB_8888)
        for (x in 0 until m.width) for (y in 0 until m.height) b.setPixel(x, y, if (m.get(x, y)) Color.BLACK else Color.WHITE)
        return b
    }

    private fun noise(): Bitmap {
        val random = java.util.Random(7)
        val pixels = IntArray(96 * 96) { Color.argb(random.nextInt(34), 255, 255, 255) }
        return Bitmap.createBitmap(pixels, 96, 96, Bitmap.Config.ARGB_8888)
    }

    private companion object {
        const val SHATTER = 1100L
        const val SURPRISE = 900L
        const val INTRO = 1900L
        val PURPLE = 0xFF7B68EE.toInt()
    }
}
