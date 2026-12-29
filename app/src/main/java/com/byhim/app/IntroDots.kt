package com.byhim.app

import android.graphics.*
import kotlin.math.*
import kotlin.random.Random

/** رسومات المقدمة بالنقط. كل جزء في الرسمة له حركة متكررة، والنقط بتمشي وراه بنعومة. */
class IntroDots(private val face: Typeface) {
    private class Move { var dx = 0f; var dy = 0f; var rot = 0f; var sx = 1f; var sy = 1f; var px = 0f; var py = 0f }
    private class Part(val move: Move.(Float) -> Unit, val draw: Canvas.() -> Unit)
    private class Target(val x: Float, val y: Float, val part: Int)
    private class Dot(val phase: Float) { var x = 0f; var y = 0f; var vx = 0f; var vy = 0f }

    private val dots = List(1800) { Dot(Random.nextFloat() * 6.3f) }
    private val buffer = FloatArray(dots.size * 2)
    private val point = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val line = Paint(fill).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val cache = HashMap<Int, Pair<List<Part>, List<Target>>>()
    private var seeded = false
    private fun Canvas.stroke(width: Float, vararg p: Float) {
        line.strokeWidth = width
        drawPath(Path().apply { moveTo(p[0], p[1]); for (j in 2 until p.size step 2) lineTo(p[j], p[j + 1]) }, line)
    }
    private fun Canvas.poly(vararg p: Float) = drawPath(Path().apply { moveTo(p[0], p[1]); for (j in 2 until p.size step 2) lineTo(p[j], p[j + 1]); close() }, fill)
    private fun Canvas.ring(x: Float, y: Float, r: Float, width: Float) { line.strokeWidth = width; drawCircle(x, y, r, line) }
    private fun Canvas.disc(x: Float, y: Float, r: Float) = drawCircle(x, y, r, fill)
    private fun Canvas.spark(x: Float, y: Float, r: Float) = drawPath(Path().apply {
        moveTo(x, y - r); quadTo(x, y, x + r, y); quadTo(x, y, x, y + r); quadTo(x, y, x - r, y); quadTo(x, y, x, y - r)
    }, fill)

    private fun twinkle(x: Float, y: Float, r: Float, shift: Float) = Part({ t ->
        px = x; py = y; sx = 1 + .35f * sin(t * 2.5f + shift); sy = sx; rot = t * 25
    }) { spark(x, y, r) }

    private fun gear(x: Float, y: Float, r: Float, speed: Float) = Part({ t -> px = x; py = y; rot = t * speed }) {
        ring(x, y, r, r * .42f)
        for (j in 0 until 8) {
            val a = j * PI.toFloat() / 4
            stroke(r * .36f, x + cos(a) * r * 1.25f, y + sin(a) * r * 1.25f, x + cos(a) * r * 1.6f, y + sin(a) * r * 1.6f)
        }
    }

    /** مدار نقط خفيف بيلف حوالين كل رسمة */
    private val orbit = Part({ t -> rot = t * 9 }) {
        for (j in 0 until 36) { val a = j * PI.toFloat() / 18; disc(cos(a) * 58, sin(a) * 58, if (j % 3 == 0) 1.6f else .9f) }
    }

    private fun Canvas.oval(l: Float, t: Float, r: Float, b: Float, width: Float) { line.strokeWidth = width; drawOval(l, t, r, b, line) }
    private fun Canvas.frame(l: Float, t: Float, r: Float, b: Float, round: Float, width: Float) { line.strokeWidth = width; drawRoundRect(l, t, r, b, round, round, line) }
    private fun still(draw: Canvas.() -> Unit) = Part({ _ -> }, draw)

    private fun parts(n: Int): List<Part> = listOf(orbit) + when (n) {
        0 -> listOf( // ساعة إيقاف وعقربها بيلف: الامتحانات
            still { ring(0f, 4f, 34f, 5f) },
            Part({ t -> dy = -max(0f, sin(t * 3f)) * 2 }) { stroke(6f, 0f, -38f, 0f, -31f); stroke(7f, -8f, -40f, 8f, -40f); stroke(5f, 25f, -24f, 31f, -30f) },
            Part({ t -> px = 0f; py = 4f; rot = t * 90 }) { stroke(4f, 0f, 4f, 0f, -20f); disc(0f, 4f, 5f) },
            Part({ t -> dy = sin(t * 2f) * 3 }) { stroke(5f, -52f, 0f, -47f, 6f, -39f, -7f) },
            Part({ t -> dy = sin(t * 2f + 2) * 3 }) { stroke(5f, 40f, 14f, 52f, 26f); stroke(5f, 52f, 14f, 40f, 26f) })
        1 -> listOf( // شاشة عرض وموجات صوت: المحاضرات
            still { frame(-38f, -38f, 38f, 14f, 7f, 4.5f) },
            Part({ t -> px = 0f; py = -12f; sx = 1 + .12f * sin(t * 3f); sy = sx }) { poly(-9f, -25f, -9f, 1f, 14f, -12f) },
            Part({ t -> py = 42f; sy = .6f + .4f * abs(sin(t * 4f)) }) { for (x in listOf(-32f, -8f, 16f)) stroke(5f, x, 24f, x, 42f) },
            Part({ t -> py = 42f; sy = .6f + .4f * abs(sin(t * 4f + 1.6f)) }) { for (x in listOf(-20f, 4f, 28f)) stroke(5f, x, 30f, x, 42f) })
        2 -> listOf( // اتنين بيتكلموا وموجات بينهم: الشات والمكالمات
            Part({ t -> dy = sin(t * 2f) * 2.5f }) { disc(-34f, -8f, 11f); stroke(10f, -44f, 22f, -40f, 13f, -28f, 13f, -24f, 22f) },
            Part({ t -> dy = sin(t * 2f + 2.5f) * 2.5f }) { disc(34f, -8f, 11f); stroke(10f, 24f, 22f, 28f, 13f, 40f, 13f, 44f, 22f) },
            Part({ t -> dx = sin(t * 3f) * 5 }) { disc(-12f, 3f, 3.5f); disc(0f, 3f, 3.5f); disc(12f, 3f, 3.5f) },
            Part({ t -> py = -18f; sx = 1 + .1f * sin(t * 4f); sy = sx }) { stroke(3.5f, -14f, -24f, 0f, -31f, 14f, -24f) },
            Part({ t -> py = -18f; sx = 1 + .1f * sin(t * 4f - 1.2f); sy = sx }) { stroke(3.5f, -22f, -34f, 0f, -45f, 22f, -34f) })
        3 -> listOf( // نواة ذكاء بمدارات وعينين بترمش: JIN
            Part({ t -> rot = t * 25 }) { oval(-48f, -17f, 48f, 17f, 2.8f) },
            Part({ t -> rot = 60 + t * 25 }) { oval(-48f, -17f, 48f, 17f, 2.8f) },
            Part({ t -> rot = 120 + t * 25 }) { oval(-48f, -17f, 48f, 17f, 2.8f) },
            still { ring(0f, 0f, 15f, 4f) },
            Part({ t -> sy = if (t % 3f < .15f) .1f else 1f }) { disc(-6f, 0f, 3.8f); disc(6f, 0f, 3.8f) })
        4 -> listOf( // صاروخ طالع: النتائج
            Part({ t -> dy = sin(t * 2.4f) * 4 }) {
                drawPath(Path().apply { moveTo(0f, -44f); cubicTo(22f, -28f, 20f, 0f, 12f, 16f); lineTo(-12f, 16f); cubicTo(-20f, 0f, -22f, -28f, 0f, -44f); close() }, line.apply { strokeWidth = 4.5f })
                ring(0f, -14f, 7f, 3.5f)
            },
            Part({ t -> dy = sin(t * 2.4f) * 4 }) { stroke(5f, -14f, 0f, -26f, 18f, -13f, 14f); stroke(5f, 14f, 0f, 26f, 18f, 13f, 14f) },
            Part({ t -> py = 20f; sy = .7f + .3f * abs(sin(t * 11f)); dy = sin(t * 2.4f) * 4 }) { poly(-9f, 22f, 9f, 22f, 0f, 46f) },
            Part({ t -> dy = (t * 40) % 24 - 12 }) { stroke(3f, -40f, -20f, -40f, -6f); stroke(3f, 40f, -30f, 40f, -16f); stroke(3f, -32f, 22f, -32f, 34f) },
            twinkle(40f, 26f, 8f, 1f))
        5 -> listOf( // هدية غطاها بيتفتح: التحديثات
            still { frame(-28f, 0f, 28f, 42f, 4f, 4.5f); stroke(5f, 0f, 2f, 0f, 40f) },
            Part({ t -> dy = -max(0f, sin(t * 2f)) * 12; rot = -max(0f, sin(t * 2f)) * 6 }) { frame(-34f, -14f, 34f, -1f, 3f, 4.5f); oval(-20f, -30f, 0f, -16f, 4f); oval(0f, -30f, 20f, -16f, 4f) },
            twinkle(-40f, -34f, 10f, 0f), twinkle(2f, -46f, 8f, 2f), twinkle(40f, -30f, 11f, 4f))
        else -> listOf( // ساعة رملية وترس: لسه بيتبني
            still { stroke(6f, -24f, -40f, 24f, -40f); stroke(6f, -24f, 40f, 24f, 40f) },
            still { stroke(4f, -18f, -36f, -18f, -26f, 0f, 0f, -18f, 26f, -18f, 36f); stroke(4f, 18f, -36f, 18f, -26f, 0f, 0f, 18f, 26f, 18f, 36f) },
            Part({ t -> dy = (t * 30) % 26 }) { disc(0f, -2f, 2.5f); disc(0f, 6f, 2f) },
            Part({ t -> py = 36f; sy = .5f + .5f * ((t % 4f) / 4f) }) { poly(-14f, 36f, 14f, 36f, 0f, 18f) },
            gear(38f, 8f, 9f, 60f))
    }

    private fun build(n: Int): Pair<List<Part>, List<Target>> {
        val list = parts(n)
        val size = 390; val k = size / 130f
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.translate(size / 2f, size / 2f); canvas.scale(k, k)
        val px = IntArray(size * size)
        val out = ArrayList<Target>()
        list.forEachIndexed { index, part ->
            bmp.eraseColor(0); part.draw(canvas)
            bmp.getPixels(px, 0, size, 0, 0, size, size)
            for (y in 0 until size step 4) for (x in 0 until size step 4)
                if (px[y * size + x] ushr 24 > 128) out.add(Target((x - size / 2) / k, (y - size / 2) / k, index))
        }
        bmp.recycle()
        out.shuffle(Random(n))
        return list to out
    }

    fun burst(force: Float) = dots.forEach { it.vx += (Random.nextFloat() - .5f) * force; it.vy += (Random.nextFloat() - .5f) * force }

    fun draw(c: Canvas, n: Int, t: Float, step: Float, cx: Float, cy: Float, scale: Float, tint: Int, shown: Float, finger: PointF?) {
        if (shown <= 0f) return
        val (parts, targets) = cache.getOrPut(n) { build(n) }
        if (targets.isEmpty()) return
        if (!seeded) { seeded = true; dots.forEach { it.x = cx + (Random.nextFloat() - .5f) * cx * 2; it.y = cy + (Random.nextFloat() - .5f) * cy * 2 } }
        val moves = parts.map { p -> Move().also { p.move(it, t) } }
        val rc = FloatArray(moves.size) { cos(moves[it].rot * PI.toFloat() / 180) }
        val rs = FloatArray(moves.size) { sin(moves[it].rot * PI.toFloat() / 180) }
        val damp = .8f.pow(step)
        dots.forEachIndexed { i, p ->
            val q = targets[i % targets.size]; val m = moves[q.part]
            val x = (q.x - m.px) * m.sx; val y = (q.y - m.py) * m.sy
            val tx = cx + (m.px + x * rc[q.part] - y * rs[q.part] + m.dx) * scale + sin(t * 1.4f + p.phase) * 1.1f
            val ty = cy + (m.py + x * rs[q.part] + y * rc[q.part] + m.dy) * scale + cos(t * 1.25f + p.phase) * 1.1f
            p.vx += (tx - p.x) * .03f * step; p.vy += (ty - p.y) * .03f * step
            finger?.let {
                val dx = p.x - it.x; val dy = p.y - it.y; val s = dx * dx + dy * dy
                if (s < 4900) { val f = (4900 - s) / 4900 * 3 * step / max(sqrt(s), 1f); p.vx += dx * f; p.vy += dy * f }
            }
            p.vx *= damp; p.vy *= damp; p.x += p.vx * step; p.y += p.vy * step
        }
        for (part in parts.indices) {
            for (odd in 0..1) {
                var count = 0
                for (i in dots.indices) if (targets[i % targets.size].part == part && (i % 3 == 0) == (odd == 1)) {
                    buffer[count++] = dots[i].x; buffer[count++] = dots[i].y
                }
                point.color = if (odd == 1) tint else Color.WHITE
                point.strokeWidth = 2.4f
                point.alpha = (shown * (if (part == 0) .6f else .95f) * 255).toInt()
                c.drawPoints(buffer, 0, count, point)
            }
        }
    }
}
