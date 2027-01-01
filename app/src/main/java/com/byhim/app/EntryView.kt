package com.byhim.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.animation.LinearInterpolator
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.BarcodeFormat
import kotlin.math.*

/** حركة الدخول للطالب الجديد: كارنيه، مسح QR، تحقق، وبعدين التسجيل. */
class EntryView(context: Context, private val onDone: () -> Unit) : View(context) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bold = resources.readex(700)
    private val gold = 0xFFE8B84B.toInt()
    private val cream = 0xFFFFE6A0.toInt()
    private val green = 0xFF0E4A45.toInt()
    private val mint = 0xFF3DDC97.toInt()
    private val qr = QRCodeWriter().encode("BYHIM", BarcodeFormat.QR_CODE, 0, 0)
    private var t = 0f // الوقت بالثواني
    private var step = 0
    private var cancelled = false

    private val clock = ValueAnimator.ofFloat(0f, END).apply {
        duration = (END * 1000).toLong()
        interpolator = LinearInterpolator()
        addUpdateListener {
            t = it.animatedValue as Float
            val now = STEPS.count { s -> t >= s }
            if (now != step) {
                step = now
                if (now == STEPS.size) Buzz.done(context) else Buzz.light(context)
            }
            invalidate()
        }
        addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(a: android.animation.Animator) {
                if (!cancelled) post(onDone)
            }
        })
    }

    init { isClickable = true }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); cancelled = false; clock.start() }
    override fun onDetachedFromWindow() { cancelled = true; clock.cancel(); super.onDetachedFromWindow() }

    /** 0..1 بنعومة بين وقتين */
    private fun seg(from: Float, to: Float): Float {
        val x = ((t - from) / (to - from)).coerceIn(0f, 1f)
        return x * x * (3 - 2 * x)
    }

    private fun fill(color: Int) = paint.apply { style = Paint.Style.FILL; this.color = color }
    private fun line(color: Int, width: Float) = paint.apply { style = Paint.Style.STROKE; this.color = color; strokeWidth = width * d }
    private fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, align: Paint.Align = Paint.Align.CENTER) {
        fill(color); paint.typeface = bold; paint.textSize = size * d; paint.textAlign = align
        c.drawText(s, x, y, paint)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        c.drawColor(0xFF0A1012.toInt())
        val cw = w * .9f; val ch = cw * .62f
        val left = (w - cw) / 2; val top = h * .30f
        val qs = ch * .42f
        val qx = left + cw * .06f; val qy = top + ch * .52f

        // دخول الكارت، اللفة، والزوم على الـ QR
        val enter = seg(0f, .5f)
        val flip = seg(1.3f, 1.9f)
        val zoom = seg(2.8f, 3.3f) - seg(5.6f, 6.1f)
        val fx = qx + qs / 2; val fy = qy + qs / 2
        val scale = 1 + zoom * (w * .52f / qs - 1)

        c.save()
        c.translate((w / 2 - fx) * zoom, (h * .42f - fy) * zoom + (1 - enter) * h * .15f)
        c.scale(scale, scale, fx, fy)
        c.scale(max(.02f, abs(cos(flip * PI)).toFloat()), 1f, w / 2, top)
        c.save()
        val shape = Path().apply { addRoundRect(left, top, left + cw, top + ch, 22 * d, 22 * d, Path.Direction.CW) }
        c.clipPath(shape)
        val back = flip >= .5f
        c.drawColor(if (back) 0xFF101312.toInt() else green)
        val wave = Path().apply {
            if (back) {
                moveTo(left, top); lineTo(left + cw * .36f, top)
                cubicTo(left + cw * .55f, top + ch * .35f, left + cw * .22f, top + ch * .65f, left + cw * .42f, top + ch)
                lineTo(left, top + ch)
            } else {
                moveTo(left + cw * .62f, top + ch)
                cubicTo(left + cw * .82f, top + ch * .95f, left + cw * .74f, top + ch * .6f, left + cw, top + ch * .42f)
                lineTo(left + cw, top + ch)
            }
            close()
        }
        c.drawPath(wave, fill(if (back) green else gold))
        c.drawPath(wave, line(gold, 2f))
        if (!back) {
            text(c, "BY HIM", w / 2, top + ch * .55f, 34f, cream)
            text(c, "منصة الامتحانات", w / 2, top + ch * .72f, 13f, Color.WHITE)
        } else {
            // صورة الطالب
            val ax = qx + qs / 2; val ay = top + ch * .27f; val r = ch * .17f
            c.drawCircle(ax, ay, r, line(gold, 2f))
            c.drawCircle(ax, ay - r * .2f, r * .28f, fill(gold))
            c.drawArc(ax - r * .55f, ay + r * .18f, ax + r * .55f, ay + r, 180f, 180f, true, fill(gold))
            // QR
            c.drawRoundRect(qx, qy, qx + qs, qy + qs, 6 * d, 6 * d, fill(cream))
            val cell = qs / qr.width
            fill(0xFF101312.toInt())
            for (x in 0 until qr.width) for (y in 0 until qr.height)
                if (qr.get(x, y)) c.drawRect(qx + x * cell, qy + y * cell, qx + (x + 1) * cell, qy + (y + 1) * cell, paint)
            val right = left + cw * .95f
            text(c, "طالب جديد", right, top + ch * .22f, 21f, mint, Paint.Align.RIGHT)
            text(c, "لسه مفيش بيانات", right, top + ch * .33f, 11f, Color.WHITE, Paint.Align.RIGHT)
            listOf("الصف", "الكود", "الحالة").forEachIndexed { i, s ->
                val y = top + ch * (.52f + i * .16f)
                text(c, s, right, y, 11f, gold, Paint.Align.RIGHT)
                c.drawRoundRect(right - cw * .22f, y + 5 * d, right, y + 10 * d, 3 * d, 3 * d, fill(0x55E8B84B))
            }
        }
        c.restore()

        // أقواس الكاميرا وخط المسح (بمقاس الكارت علشان يتزوموا معاه)
        if (t in 2.1f..4.5f) {
            val m = qs * .1f; val len = qs * .22f
            val pen = line(Color.WHITE, 3f / scale)
            for (sx in listOf(-1, 1)) for (sy in listOf(-1, 1)) {
                val x = fx + sx * (qs / 2 + m); val y = fy + sy * (qs / 2 + m)
                c.drawLine(x, y, x - sx * len, y, pen); c.drawLine(x, y, x, y - sy * len, pen)
            }
            if (t > 3.3f) {
                val p = abs(((t - 3.3f) * 1.6f) % 2f - 1f)
                val y = qy + qs * p
                c.drawRect(qx, y - qs * .025f, qx + qs, y + qs * .025f, fill(0xCC3DDC97.toInt()))
            }
        }
        c.restore()

        // دواير المسح التاني
        if (t in 4.5f..5.6f) {
            val cy = h * .42f
            for ((i, r) in listOf(w * .40f, w * .46f).withIndex()) {
                c.drawCircle(w / 2, cy, r, line(0x33FFFFFF, 2f))
                c.drawArc(w / 2 - r, cy - r, w / 2 + r, cy + r, t * 300 * (1 - 2 * i), 110f, false, line(Color.WHITE, 4f))
            }
        }

        val caption = when {
            t < 2.1f -> "بنجهز الكارنيه…"
            t < 3.3f -> "الكاميرا على الـ QR"
            t < 4.5f -> "مسح 1 من 2…"
            t < 5.6f -> "مسح 2 من 2…"
            t < 6.4f -> "طالب جديد"
            else -> null
        }
        if (caption != null) text(c, caption, w / 2, h * .86f, 15f, if (t >= 5.6f) gold else Color.WHITE)

        // كارت التحقق بيطلع من تحت
        val up = seg(6.4f, 6.9f)
        if (up <= 0f) return
        val st = h - 190 * d * up
        val found = t >= 8.2f
        c.drawRoundRect(0f, st, w, h + 30 * d, 26 * d, 26 * d, fill(0xFF16211F.toInt()))
        val r = w - 24 * d
        text(c, if (found) "طالب جديد، سجّل الأول" else "بنتحقق من بياناتك…", r, st + 48 * d, 19f, if (found) gold else Color.WHITE, Paint.Align.RIGHT)
        c.drawRoundRect(24 * d, st + 66 * d, r, st + 70 * d, 2 * d, 2 * d, fill(0x33FFFFFF))
        val done = seg(6.9f, 8.2f)
        c.drawRoundRect(r - (r - 24 * d) * done, st + 66 * d, r, st + 70 * d, 2 * d, 2 * d, fill(if (found) gold else mint))
        text(c, "بندور على حسابك", r, st + 110 * d, 14f, Color.WHITE, Paint.Align.RIGHT)
        if (found) text(c, "مفيش حساب  !", 24 * d, st + 110 * d, 13f, gold, Paint.Align.LEFT)
        else c.drawArc(28 * d, st + 96 * d, 44 * d, st + 112 * d, t * 360, 270f, false, line(mint, 2.5f))
    }

    private companion object {
        const val END = 9.6f
        val STEPS = floatArrayOf(1.3f, 3.3f, 4.5f, 5.6f, 8.2f).toList()
    }
}
