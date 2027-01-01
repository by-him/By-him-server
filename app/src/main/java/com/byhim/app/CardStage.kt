package com.byhim.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.animation.LinearInterpolator
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlin.math.cos
import kotlin.math.sin

data class CardData(
    val name: String, val note: String, val grade: String = "", val code: String = "",
    val phone: String = "", val parent: String = "", val qr: String = "BYHIM"
)

enum class Seal { OK, BAD, OFFLINE, STOP, NEW }

/** خطوة في الحركة: مدتها، بتبدأ بإيه، وبتتحرك إزاي من 0 لـ 1. */
class Step(val ms: Long, val start: () -> Unit = {}, val frame: (Float) -> Unit = {})

/** الكارنيه وكل حركاته. الرسم كله على مقاس 330×208. */
class CardStage(context: Context) : View(context) {
    private var data = CardData("لحظة…", "")
    private var qrBits = qr("BYHIM")
    private var flip = 0f
    private var zoom = 0f
    private var drop = 0f
    private var shake = 0f
    private var scan = -1f
    private var beam = -1f
    private var search = -1f
    private var print = 1f
    private var read = 1f
    private var seal: Seal? = null
    private var sealIn = 0f
    private var sealDown = 0f

    private var animator: ValueAnimator? = null
    private var run = 0

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val camera = Camera()
    private val matrix3d = Matrix()
    private val medium = resources.readex(500)
    private val bold = resources.readex(700)
    private val grain = BitmapShader(noise(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    private val cap = Path().apply {
        moveTo(50f, 8f); lineTo(98f, 32f); lineTo(50f, 56f); lineTo(2f, 32f); close()
        moveTo(20f, 50f); lineTo(46f, 63f); lineTo(46f, 94f); quadTo(28f, 88f, 20f, 76f); close()
        moveTo(80f, 50f); lineTo(54f, 63f); lineTo(54f, 94f); quadTo(72f, 88f, 80f, 76f); close()
    }

    // ---------- الحركة ----------

    fun play(steps: List<Step>, done: () -> Unit = {}) {
        val id = ++run
        animator?.cancel()
        fun next(i: Int) {
            if (id != run) return
            val step = steps.getOrNull(i) ?: return done()
            step.start()
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = step.ms
                interpolator = LinearInterpolator()
                addUpdateListener { if (id == run) { step.frame(it.animatedValue as Float); invalidate() } }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) { if (id == run) post { next(i + 1) } }
                })
                start()
            }
        }
        next(0)
    }

    override fun onDetachedFromWindow() {
        run++
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    fun reset() {
        run++
        animator?.cancel()
        data = CardData("لحظة…", ""); qrBits = qr("BYHIM")
        flip = 0f; zoom = 0f; drop = 0f; shake = 0f; scan = -1f; beam = -1f; search = -1f
        print = 1f; read = 1f; seal = null; sealIn = 0f; sealDown = 0f
        invalidate()
    }

    private fun ease(p: Float) = p * p * (3 - 2 * p)

    /** الكارنيه يدخل من تحت ويلف على ضهره. */
    fun intro() = listOf(
        Step(700, { drop = 1f }) { drop = 1 - ease(it) },
        Step(500),
        Step(800) { flip = ease(it) }
    )

    /** الكاميرا تقرب على الـ QR والإطار يمسحه. */
    fun scanQr() = listOf(
        Step(800) { zoom = ease(it) },
        Step(1600, { scan = 0f }) { scan = it },
        Step(600, { scan = -1f }) { zoom = 1 - ease(it) }
    )

    fun searching() = listOf(
        Step(2000, { search = 0f }) { search = it },
        Step(400) { },
        Step(1, { search = -1f })
    )

    /** كارنيه جديد يتطبع بخط ليزر. */
    fun printNew(new: CardData) = listOf(
        Step(600) { drop = ease(it) },
        Step(1800, { set(new); drop = 0f; flip = 1f; print = 0f }) { print = it }
    )

    fun readData(new: CardData) = listOf(
        Step(1200, { set(new); read = 0f; beam = 0f }) { beam = it; read = it },
        Step(1, { beam = -1f; read = 1f })
    )

    fun stamp(kind: Seal) = listOf(
        Step(500, { seal = kind; sealDown = 0f }) { sealIn = ease(it); if (kind == Seal.BAD) shake = sin(it * 30f) * 10f * (1 - it) },
        Step(900),
        Step(500) { sealDown = ease(it) }
    )

    private fun set(new: CardData) { data = new; qrBits = qr(new.qr) }

    /** صورة ضهر الكارنيه علشان تتحفظ. */
    fun snapshot(): Bitmap {
        val b = Bitmap.createBitmap(990, 624, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.scale(3f, 3f)
        val old = read; read = 1f
        back(c)
        read = old
        return b
    }

    // ---------- الرسم ----------

    override fun onDraw(c: Canvas) {
        val d = resources.displayMetrics.density
        val u = minOf((width - 30 * d) / 330f, height / 300f)
        val cx = width / 2f
        val cy = height * .44f

        c.save()
        c.translate(cx, cy)
        c.scale(u, u)

        // الكارت: الـ QR مركزه (-108, 47) من نص الكارت، فالزووم بيجيبه في النص بالظبط
        c.save()
        val k = 1 + zoom
        c.translate(108f * 2 * zoom + shake, -47f * 2 * zoom + drop * 420f)
        c.scale(k, k)
        val angle = flip * 180f
        val showBack = angle > 90f
        camera.save()
        camera.rotateY(if (showBack) angle - 180f else angle)
        camera.getMatrix(matrix3d)
        camera.restore()
        c.concat(matrix3d)
        c.translate(-165f, -104f)
        if (showBack) {
            c.save()
            if (print < 1f) c.clipRect(0f, 0f, 330f, 208f * print)
            back(c)
            c.restore()
            if (print < 1f) {
                fill(Color.WHITE); paint.setShadowLayer(10f, 0f, 0f, Color.WHITE)
                c.drawRect(-8f, 208f * print - 2, 338f, 208f * print + 2, paint)
                paint.clearShadowLayer()
            }
            if (beam >= 0f) drawBeam(c)
        } else front(c)
        c.restore()

        if (scan >= 0f) drawScan(c)
        if (search >= 0f) drawSearch(c)
        seal?.let { drawSeal(c, it) }
        c.restore()
    }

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

    private fun mark(c: Canvas, x: Float, y: Float, size: Float, color: Int) {
        c.save(); c.translate(x, y); c.scale(size / 100f, size / 100f)
        fill(color); c.drawPath(cap, paint); c.restore()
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
        mark(c, 70f, 84f, 40f, Color.WHITE)
        text(c, "BY HIM", 120f, 116f, 34f, Color.WHITE, Paint.Align.LEFT, bold)
    }

    private fun back(c: Canvas) {
        base(c) {
            glow(c, 82f, 94f, 181f, 166f, 0xFF4A4A4A.toInt())
            glow(c, 0f, 208f, 231f, 208f, 0xFFCFCFCF.toInt())
        }
        mark(c, 20f, 20f, 24f, Color.WHITE)
        text(c, "BY HIM", 52f, 37f, 13f, Color.WHITE, Paint.Align.LEFT, bold)

        fill(Color.WHITE)
        c.drawRoundRect(20f, 114f, 94f, 188f, 6f, 6f, paint)
        paint.isFilterBitmap = false
        c.drawBitmap(qrBits, null, RectF(24f, 118f, 90f, 184f), paint)
        paint.isFilterBitmap = true

        text(c, data.name, 310f, 78f, 19f, Color.WHITE, face = bold)
        text(c, data.note, 310f, 98f, 10f, 0xFFBBBBBB.toInt())
        listOf("الصف" to data.grade, "الكود" to data.code, "الموبايل" to data.phone, "ولي الأمر" to data.parent)
            .forEachIndexed { i, (label, value) ->
                val y = 122f + i * 21f
                if (value.isEmpty() || read < (i + 1) * .18f) {
                    fill(0x2EFFFFFF)
                    c.drawRoundRect(226f, y - 7, 310f, y - 2, 3f, 3f, paint)
                    return@forEachIndexed
                }
                // الأرقام بتتلخبط لحظة قبل ما تثبت
                val shown = if (read >= (i + 1) * .18f + .22f) value
                    else value.map { if (it.isDigit()) ('0'..'9').random() else it }.joinToString("")
                text(c, shown, 310f, y, 11f, Color.WHITE)
                val w = paint.measureText(shown)
                text(c, label, 302f - w, y, 9f, 0xFF999999.toInt())
            }
    }

    private fun drawBeam(c: Canvas) {
        val x = -100f + beam * 430f
        fill(Color.WHITE)
        paint.shader = LinearGradient(x, 0f, x + 100f, 0f, 0x00FFFFFF, 0x99FFFFFF.toInt(), Shader.TileMode.CLAMP)
        c.save(); c.clipRect(0f, 0f, 330f, 208f)
        c.drawRect(x, 0f, x + 100f, 208f, paint)
        fill(Color.WHITE); c.drawRect(x + 98f, 0f, x + 101f, 208f, paint)
        c.restore()
    }

    private fun drawScan(c: Canvas) {
        val r = 95f
        paint.shader = null; paint.style = Paint.Style.STROKE; paint.strokeWidth = 4f; paint.color = Color.WHITE
        for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) {
            c.drawPath(Path().apply {
                moveTo(sx * r, sy * (r - 40)); lineTo(sx * r, sy * (r - 16))
                quadTo(sx * r, sy * r, sx * (r - 16), sy * r); lineTo(sx * (r - 40), sy * r)
            }, paint)
        }
        // رايح جاي
        val t = scan * 2
        val y = -74f + 148f * (if (t <= 1) t else 2 - t)
        fill(Color.WHITE)
        paint.shader = LinearGradient(0f, y - 40, 0f, y, 0x00FFFFFF, 0x80FFFFFF.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(-82f, maxOf(-82f, y - 40), 82f, y, paint)
        fill(Color.WHITE); c.drawRect(-82f, y, 82f, y + 2, paint)
    }

    /** سجل الطلاب بيجري ويقف على خانة فاضية. */
    private fun drawSearch(c: Canvas) {
        fill(0xD9000000.toInt()); c.drawRect(-400f, -300f, 400f, 400f, paint)
        val scroll = 702f * (1 - (1 - search) * (1 - search) * (1 - search))
        val widths = intArrayOf(120, 90, 140, 105, 130, 80, 115, 145, 95, 125, 100, 135, 85)
        for (i in 0..13) {
            val y = i * 54f - scroll
            if (y < -110 || y > 110) continue
            val fade = (255 * (1 - kotlin.math.abs(y) / 130f)).toInt()
            fill(Color.argb(fade, 30, 30, 30))
            c.drawRoundRect(-140f, y - 23, 140f, y + 23, 14f, 14f, paint)
            if (i == 13) {
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f; paint.color = Color.argb(fade, 255, 255, 255)
                c.drawRoundRect(-140f, y - 23, 140f, y + 23, 14f, 14f, paint)
                text(c, "مكانك لسه فاضي", 0f, y + 5, 15f, paint.color, Paint.Align.CENTER, bold)
            } else {
                fill(Color.argb(fade / 4, 255, 255, 255))
                c.drawCircle(112f, y, 14f, paint)
                c.drawRoundRect(86f - widths[i], y - 4, 86f, y + 4, 4f, 4f, paint)
            }
        }
    }

    private fun drawSeal(c: Canvas, kind: Seal) {
        if (sealDown < 1f) { fill(Color.argb((170 * sealIn * (1 - sealDown)).toInt(), 0, 0, 0)); c.drawRect(-400f, -300f, 400f, 400f, paint) }
        c.save()
        c.translate(0f, 140f * sealDown)
        val k = (2.4f - 1.4f * sealIn) * (1 - .45f * sealDown)
        c.scale(k, k)
        val edge = Path()
        for (i in 0 until 36) {
            val a = i * Math.PI.toFloat() / 18
            val r = if (i % 2 == 0) 66f else 58f
            if (i == 0) edge.moveTo(r * cos(a), r * sin(a)) else edge.lineTo(r * cos(a), r * sin(a))
        }
        edge.close()
        fill(0xFF0D0D0D.toInt()); c.drawPath(edge, paint)
        paint.style = Paint.Style.STROKE; paint.color = Color.WHITE; paint.strokeWidth = 3f
        c.drawPath(edge, paint)
        paint.strokeWidth = 8f; paint.strokeCap = Paint.Cap.ROUND
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = c.drawLine(x1, y1, x2, y2, paint)
        when (kind) {
            Seal.OK -> { line(-30f, 2f, -8f, 24f); line(-8f, 24f, 32f, -20f) }
            Seal.BAD -> { line(-24f, -24f, 24f, 24f); line(24f, -24f, -24f, 24f) }
            Seal.OFFLINE -> { line(0f, -28f, 0f, 8f); line(0f, 27f, 0f, 28f) }
            Seal.STOP -> { line(-13f, -24f, -13f, 24f); line(13f, -24f, 13f, 24f) }
            Seal.NEW -> { line(0f, -28f, 0f, 28f); line(-28f, 0f, 28f, 0f) }
        }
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
}
