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

    private val dots = List(2100) { Dot(Random.nextFloat() * 6.3f) }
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

    private fun Canvas.frame(l: Float, t: Float, r: Float, b: Float, round: Float, width: Float) { line.strokeWidth = width; drawRoundRect(l, t, r, b, round, round, line) }
    private fun Canvas.word(s: String, x: Float, y: Float, size: Float) = drawText(s, x, y, Paint(fill).apply {
        typeface = face; textAlign = Paint.Align.CENTER; textSize = size; fontVariationSettings = "'wght' 700"
    })
    private fun still(draw: Canvas.() -> Unit) = Part({ _ -> }, draw)
    private fun beat(x: Float, y: Float, draw: Canvas.() -> Unit) = Part({ t -> px = x; py = y; sx = 1 + .09f * sin(t * 4f); sy = sx }, draw)
    private fun bob(shift: Float, amp: Float, draw: Canvas.() -> Unit) = Part({ t -> dy = sin(t * 2f + shift) * amp }, draw)

    private fun parts(n: Int): List<Part> = when (n) {
        0 -> listOf( // سؤال واختيارات، والإجابة الصح بتنبض
            bob(0f, 1.5f) { word("7×8 = ؟", 0f, -26f, 24f) },
            still { frame(-50f, -10f, -4f, 14f, 8f, 2.6f); word("54", -27f, 7f, 15f) },
            still { frame(-50f, 22f, -4f, 46f, 8f, 2.6f); word("48", -27f, 39f, 15f) },
            still { frame(4f, 22f, 50f, 46f, 8f, 2.6f); word("64", 27f, 39f, 15f) },
            beat(27f, 2f) { frame(4f, -10f, 50f, 14f, 8f, 4.5f); word("56 ✓", 27f, 7f, 15f) })
        1 -> listOf( // مشغّل الدرس وتحته الملخص
            still { frame(-50f, -46f, 50f, 12f, 8f, 3.5f) },
            beat(0f, -17f) { poly(-10f, -31f, -10f, -3f, 15f, -17f) },
            Part({ t -> px = -44f; sx = .08f + .92f * ((t % 5f) / 5f) }) { stroke(5f, -44f, 22f, 44f, 22f) },
            bob(0f, 1f) { word("الملخص", 25f, 44f, 14f); stroke(3.5f, -46f, 36f, -4f, 36f); stroke(3.5f, -34f, 46f, -4f, 46f) })
        2 -> listOf( // رسالتين ومكالمة بترن
            bob(0f, 2.5f) { frame(-6f, -48f, 50f, -22f, 12f, 3f); word("فاهم؟", 22f, -30f, 15f) },
            bob(2.5f, 2.5f) { frame(-50f, -14f, 8f, 12f, 12f, 3f); word("أيوه ✓", -21f, 4f, 15f) },
            Part({ t -> px = 0f; py = 34f; rot = if (t % 2.4f < .9f) sin(t * 30f) * 12 else 0f }) {
                drawArc(-18f, 26f, 18f, 58f, 210f, 120f, false, line.apply { strokeWidth = 7f }); disc(-16f, 34f, 6f); disc(16f, 34f, 6f)
            },
            beat(0f, 34f) { stroke(3f, -34f, 26f, -38f, 34f, -34f, 42f); stroke(3f, 34f, 26f, 38f, 34f, 34f, 42f) })
        3 -> listOf( // روبوت JIN بيفكر ويجاوب
            bob(0f, 2f) { frame(-30f, -24f, 30f, 22f, 16f, 4f); stroke(4f, -38f, -6f, -38f, 8f); stroke(4f, 38f, -6f, 38f, 8f); stroke(4f, -10f, 11f, 0f, 14f, 10f, 11f) },
            Part({ t -> py = -5f; sy = if (t % 3f < .18f) .15f else 1f; dy = sin(t * 2f) * 2 }) { disc(-12f, -5f, 5f); disc(12f, -5f, 5f) },
            beat(0f, -40f) { disc(0f, -40f, 4.5f); stroke(3f, 0f, -36f, 0f, -26f) },
            bob(2f, 3f) { word("؟", 40f, -28f, 24f) },
            still { word("JIN", 0f, 46f, 20f) })
        4 -> listOf( // درجتك وأعمدة بتعلى
            beat(0f, -34f) { word("95%", 0f, -24f, 30f) },
            Part({ t -> py = 42f; sy = .75f + .25f * sin(t * 2f) }) { drawRoundRect(-40f, 22f, -28f, 42f, 3f, 3f, fill) },
            Part({ t -> py = 42f; sy = .8f + .2f * sin(t * 2f - 1) }) { drawRoundRect(-6f, 8f, 6f, 42f, 3f, 3f, fill) },
            Part({ t -> py = 42f; sy = .85f + .15f * sin(t * 2f - 2) }) { drawRoundRect(28f, -8f, 40f, 42f, 3f, 3f, fill) },
            still { stroke(3.5f, -48f, 48f, 48f, 48f) })
        5 -> listOf( // سحابة وتنزيل على الموبايل
            bob(0f, 2f) {
                drawPath(Path().apply { moveTo(-30f, -20f); cubicTo(-48f, -20f, -46f, -44f, -26f, -40f); cubicTo(-22f, -58f, 14f, -58f, 18f, -40f)
                    cubicTo(44f, -46f, 50f, -20f, 30f, -20f); close() }, line.apply { strokeWidth = 4f })
            },
            Part({ t -> dy = ((t % 1.6f) / 1.6f) * 16 - 8 }) { stroke(6f, 0f, -12f, 0f, 12f); stroke(6f, -10f, 3f, 0f, 13f, 10f, 3f) },
            still { stroke(4.5f, -28f, 18f, -28f, 28f, 28f, 28f, 28f, 18f) },
            beat(0f, 44f) { word("جديد", 0f, 49f, 18f) })
        else -> listOf( // طوب بيترص وخوذة: لسه بيتبني
            bob(0f, 2.5f) { drawArc(-22f, -40f, 22f, 4f, 180f, 180f, false, line.apply { strokeWidth = 5f }); stroke(5f, -30f, -18f, 30f, -18f); stroke(4f, 0f, -40f, 0f, -26f) },
            Part({ t -> dy = -18 * max(0f, 1 - (t % 4f)) }) { frame(-14f, -6f, 14f, 8f, 3f, 3f) },
            Part({ t -> dy = -18 * max(0f, 1 - ((t + .6f) % 4f)) }) { frame(-30f, 12f, -2f, 26f, 3f, 3f); frame(2f, 12f, 30f, 26f, 3f, 3f) },
            still { frame(-46f, 30f, -18f, 44f, 3f, 3f); frame(-14f, 30f, 14f, 44f, 3f, 3f); frame(18f, 30f, 46f, 44f, 3f, 3f) })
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
                point.alpha = (shown * .95f * 255).toInt()
                c.drawPoints(buffer, 0, count, point)
            }
        }
    }
}
