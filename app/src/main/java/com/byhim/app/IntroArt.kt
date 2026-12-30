package com.byhim.app

import kotlin.math.*
import kotlin.random.Random

/** أشكال المقدمة (كوتلن صافي) في مساحة 100×100. الطبقة 0 ثابتة، و1 هي الجزء المتحرك. */
class IntroArt {
    private class Shape(val layer: Int, val cut: Boolean, val inside: (Float, Float) -> Boolean)
    private val shapes = ArrayList<Shape>()
    private var layer = 0

    private fun add(cut: Boolean = false, inside: (Float, Float) -> Boolean) { shapes.add(Shape(layer, cut, inside)) }
    private fun disc(cx: Float, cy: Float, r: Float, cut: Boolean = false) = add(cut) { x, y -> hypot(x - cx, y - cy) <= r }
    private fun ring(cx: Float, cy: Float, r: Float, t: Float) = add { x, y -> abs(hypot(x - cx, y - cy) - r) <= t / 2 }
    private fun rect(l: Float, t: Float, r: Float, b: Float, round: Float, cut: Boolean = false) = add(cut) { x, y ->
        x in l..r && y in t..b && hypot(x - x.coerceIn(l + round, r - round), y - y.coerceIn(t + round, b - round)) <= round
    }
    private fun line(x0: Float, y0: Float, x1: Float, y1: Float, t: Float, cut: Boolean = false) = add(cut) { x, y ->
        val dx = x1 - x0; val dy = y1 - y0
        val k = (((x - x0) * dx + (y - y0) * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f)
        hypot(x - x0 - dx * k, y - y0 - dy * k) <= t / 2
    }
    private fun poly(vararg v: Float) = add { x, y ->
        var odd = false
        var j = v.size - 2
        for (i in v.indices step 2) {
            if ((v[i + 1] > y) != (v[j + 1] > y) && x < (v[j] - v[i]) * (y - v[i + 1]) / (v[j + 1] - v[i + 1]) + v[i]) odd = !odd
            j = i
        }
        odd
    }

    private fun scene(n: Int) {
        shapes.clear(); layer = 0
        when (n) {
            0 -> { // لابتوب شغال عليه المحاضرة
                rect(10f, 10f, 90f, 68f, 8f); rect(16f, 16f, 84f, 62f, 4f, true)
                poly(2f, 74f, 98f, 74f, 92f, 86f, 8f, 86f); line(40f, 77f, 60f, 77f, 3f, true)
                layer = 1
                ring(50f, 39f, 15f, 4f); poly(45f, 30f, 60f, 39f, 45f, 48f)
            }
            1 -> { // عدسة كبيرة جواها علامة غلط
                ring(42f, 40f, 34f, 9f); line(67f, 66f, 92f, 92f, 14f)
                layer = 1
                line(29f, 27f, 55f, 53f, 10f); line(55f, 27f, 29f, 53f, 10f)
            }
            2 -> { // راس JIN الروبوت ونجمة سحرية
                rect(14f, 30f, 82f, 88f, 20f); rect(23f, 42f, 73f, 72f, 12f, true)
                rect(4f, 49f, 11f, 70f, 3f); rect(85f, 49f, 92f, 70f, 3f)
                line(48f, 30f, 48f, 17f, 4f); disc(48f, 12f, 7f)
                disc(37f, 54f, 6f); disc(59f, 54f, 6f); line(38f, 66f, 58f, 66f, 4f)
                layer = 1
                poly(85f, 2f, 89f, 13f, 100f, 17f, 89f, 21f, 85f, 32f, 81f, 21f, 70f, 17f, 81f, 13f)
            }
            3 -> { // أعمدة وسهم طالع
                for (k in 0..3) rect(6f + k * 24, 74f - k * 14, 22f + k * 24, 96f, 4f)
                layer = 1
                line(8f, 56f, 32f, 36f, 6f); line(32f, 36f, 50f, 45f, 6f); line(50f, 45f, 88f, 9f, 6f)
                poly(72f, 4f, 95f, 2f, 93f, 25f)
            }
            4 -> { // جرس إشعارات
                disc(50f, 14f, 7f)
                poly(50f, 14f, 66f, 20f, 74f, 34f, 77f, 56f, 88f, 74f, 12f, 74f, 23f, 56f, 26f, 34f, 34f, 20f)
                rect(10f, 71f, 90f, 80f, 4f); disc(50f, 88f, 9f); rect(38f, 70f, 62f, 82f, 1f)
                layer = 1
                for (k in 0..1) { line(10f - k * 7, 22f + k * 2, 4f - k * 4, 46f, 4f); line(90f + k * 7, 22f + k * 2, 96f + k * 4, 46f, 4f) }
            }
            else -> { // ترس بيلف
                layer = 1
                ring(50f, 50f, 24f, 14f)
                for (k in 0..7) { val a = k * PI.toFloat() / 4; line(50 + cos(a) * 30, 50 + sin(a) * 30, 50 + cos(a) * 42, 50 + sin(a) * 42, 11f) }
            }
        }
    }

    /** [COUNT] ذرّة عشوائية جوه الشكل: (x, y, طبقة) و x,y من -50 لـ50. */
    fun points(n: Int): FloatArray {
        scene(n)
        val r = Random(n + 7)
        val out = FloatArray(COUNT * 3)
        var i = 0
        while (i < COUNT) {
            val x = r.nextFloat() * 112 - 6
            val y = r.nextFloat() * 112 - 6
            var hit = -1
            for (s in shapes) if (s.inside(x, y)) hit = if (s.cut) -1 else s.layer
            if (hit < 0) continue
            out[i * 3] = x - 50; out[i * 3 + 1] = y - 50; out[i * 3 + 2] = hit.toFloat(); i++
        }
        return out
    }

    companion object { const val COUNT = 2600 }
}
