package com.byhim.app

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import kotlin.math.*
import kotlin.random.Random

/** كل تاج ليه اسم ولون وشكل. الشكل بيترسم في مربع من -50 لـ 50. */
enum class OrbTag(val label: String, val color: Long) {
    NEW("جديد", 0xFF2EE6A6), BACKEND("باك إند", 0xFF5CC8FF), FRONTEND("فرونت إند", 0xFFFF5CA8),
    FIX("تصليح", 0xFFFFB03A), NEWS("أخبار", 0xFFC4B0FF);

    companion object {
        fun of(s: String) = when (s.trim()) {
            "إصلاح" -> FIX
            "داخلي" -> BACKEND
            "شكل" -> FRONTEND
            "أخبار جديدة" -> NEWS
            else -> values().firstOrNull { it.label == s.trim() } ?: NEW
        }
    }

    fun draw(c: Canvas) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE }
        val line = Paint(fill).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        fun stroke(w: Float, vararg p: Float) {
            line.strokeWidth = w
            c.drawPath(Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]) }, line)
        }
        when (this) {
            NEW -> c.drawPath(Path().apply {
                moveTo(0f, -48f); quadTo(0f, 0f, 48f, 0f); quadTo(0f, 0f, 0f, 48f)
                quadTo(0f, 0f, -48f, 0f); quadTo(0f, 0f, 0f, -48f)
            }, fill)
            BACKEND -> for (y in listOf(-30f, 0f, 30f)) c.drawRoundRect(-42f, y - 11, 42f, y + 11, 8f, 8f, fill)
            FRONTEND -> {
                stroke(11f, -22f, -24f, -46f, 0f, -22f, 24f); stroke(11f, 22f, -24f, 46f, 0f, 22f, 24f)
                stroke(10f, 9f, -36f, -9f, 36f)
            }
            FIX -> {
                line.strokeWidth = 17f; c.drawArc(-2f, -36f, 36f, 2f, -6f, 281f, false, line)
                stroke(19f, 4f, -4f, -34f, 34f)
            }
            NEWS -> {
                c.drawPath(Path().apply { moveTo(-28f, -12f); lineTo(30f, -40f); lineTo(30f, 30f); lineTo(-28f, 10f); close() }, fill)
                c.drawRect(-44f, -12f, -30f, 10f, fill); stroke(13f, -20f, 12f, -12f, 42f)
            }
        }
    }
}

/** الأورب: نقط بتتحرك من شكلها الحالي لشكل التاج الجديد. بيترسم جوه صفحة التحديث (بالـ dp). */
class TagOrbs {
    private class Dot(var x: Float = 0f, var y: Float = 0f, var vx: Float = 0f, var vy: Float = 0f)
    private val dots = List(900) { Dot((Random.nextFloat() - .5f) * 400, (Random.nextFloat() - .5f) * 400) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private var targets = emptyList<PointF>() // من -0.5 لـ 0.5
    var tag: OrbTag? = null
        private set

    fun show(next: OrbTag) {
        if (next == tag) return
        tag = next
        val bmp = Bitmap.createBitmap(200, 200, Bitmap.Config.ALPHA_8)
        val c = Canvas(bmp)
        c.translate(100f, 100f); c.scale(1.6f, 1.6f)
        next.draw(c)
        val found = ArrayList<PointF>()
        for (y in 0 until 200 step 4) for (x in 0 until 200 step 4)
            if (Color.alpha(bmp.getPixel(x, y)) > 128) found.add(PointF(x / 200f - .5f, y / 200f - .5f))
        bmp.recycle()
        targets = found.shuffled()
        burst(20f)
    }

    fun burst(power: Float) = dots.forEach { it.vx += (Random.nextFloat() - .5f) * power; it.vy += (Random.nextFloat() - .5f) * power }

    /** fill: نسبة التنزيل، النقط بتنور من تحت لفوق. */
    fun draw(c: Canvas, cx: Float, cy: Float, size: Float, finger: PointF?, step: Float, fill: Float) {
        if (targets.isEmpty()) return
        val t = SystemClock.uptimeMillis() % 1_000_000 / 700f
        val damp = .85f.pow(step)
        val color = (tag ?: OrbTag.NEW).color.toInt()
        val level = cy + size * .4f - size * .8f * fill
        dots.forEachIndexed { i, p ->
            val q = targets[i % targets.size]
            val tx = q.x * size + sin(t + i); val ty = q.y * size + cos(t + i)
            p.vx = (p.vx + (tx - p.x) * .016f * step) * damp
            p.vy = (p.vy + (ty - p.y) * .016f * step) * damp
            finger?.let {
                val dx = cx + p.x - it.x; val dy = cy + p.y - it.y; val r = max(1f, hypot(dx, dy))
                if (r < 55) { val f = (55 - r) / 55 * 4f * step; p.vx += dx / r * f; p.vy += dy / r * f }
            }
            p.x += p.vx * step; p.y += p.vy * step
            paint.color = if (i % 3 == 0) color else Color.WHITE
            paint.alpha = if (cy + p.y >= level) 255 else 70
            paint.strokeWidth = 1.4f + i % 4 * .65f
            c.drawPoint(cx + p.x, cy + p.y, paint)
        }
    }
}
