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

    private fun box(l: Float, t: Float, r: Float, b: Float, round: Float, w: Float = 2.6f) {
        rect(l, t, r, b, round); rect(l + w, t + w, r - w, b - w, round - w / 2, true)
    }
    private fun person(x: Float, y: Float) { ring(x, y, 10f, 2.2f); disc(x, y - 3, 3.6f); rect(x - 6, y + 2, x + 6, y + 8, 3f) }

    private fun scene(n: Int) {
        shapes.clear(); layer = 0
        when (n) {
            0 -> { // لابتوب: زرار التشغيل يفتح المحاضرة، وقبعة تنزل عليه
                box(12f, 30f, 88f, 80f, 7f, 3.5f); poly(3f, 84f, 97f, 84f, 91f, 94f, 9f, 94f)
                line(41f, 87f, 59f, 87f, 2.5f, true)
                layer = 1; ring(50f, 55f, 13f, 3.5f); poly(46f, 47f, 59f, 55f, 46f, 63f)
                layer = 2; line(22f, 43f, 62f, 43f, 4.5f)
                layer = 3; line(22f, 54f, 76f, 54f, 3.5f); line(22f, 62f, 66f, 62f, 3.5f)
                layer = 4; line(22f, 72f, 78f, 72f, 3f); disc(78f, 72f, 3.5f)
                layer = 5; poly(50f, 0f, 78f, 11f, 50f, 22f, 22f, 11f); poly(34f, 19f, 50f, 25f, 66f, 19f, 66f, 29f, 50f, 33f, 34f, 29f)
                line(74f, 13f, 74f, 28f, 2.2f); disc(74f, 30f, 3.2f)
            }
            1 -> { // ورقة امتحان: العدسة تلاقي الغلطة فتتصلح
                box(8f, 6f, 74f, 98f, 8f, 3f); rect(27f, 1f, 55f, 12f, 4f)
                for (k in 0..3) {
                    val y = 28f + k * 18
                    line(36f, y - 3, 64f, y - 3, 3.4f); line(36f, y + 4, 54f, y + 4, 2.4f)
                    if (k != 2) { line(17f, y, 21f, y + 4, 3.6f); line(21f, y + 4, 29f, y - 5, 3.6f) }
                }
                layer = 2; line(18f, 59f, 28f, 69f, 4f); line(28f, 59f, 18f, 69f, 4f)
                layer = 1; ring(23f, 28f, 14f, 4.5f); line(33f, 38f, 45f, 50f, 7f)
            }
            2 -> { // شات: سؤال الطالب، JIN بيكتب، الشرح، وفهمت
                person(88f, 17f)
                ring(12f, 52f, 10f, 2.2f); box(6f, 48f, 18f, 58f, 3f, 1.8f); disc(9.5f, 53f, 1.6f); disc(14.5f, 53f, 1.6f)
                line(12f, 48f, 12f, 44f, 1.6f); disc(12f, 43f, 2f)
                layer = 1; box(30f, 4f, 74f, 29f, 9f); poly(72f, 18f, 80f, 21f, 72f, 25f)
                line(45f, 11f, 50f, 8.5f, 3f); line(50f, 8.5f, 56f, 11f, 3f); line(56f, 11f, 51f, 17f, 3f); line(51f, 17f, 51f, 19f, 3f); disc(51f, 24f, 2.2f)
                layer = 2; for (k in 0..2) disc(34f + k * 9, 52f, 3f)
                layer = 3; box(27f, 36f, 96f, 70f, 9f); poly(29f, 49f, 23f, 53f, 29f, 57f)
                layer = 4; line(36f, 45f, 86f, 45f, 3f)
                layer = 5; line(36f, 53f, 78f, 53f, 3f); line(36f, 61f, 68f, 61f, 3f)
                layer = 6; box(40f, 76f, 74f, 97f, 9f); poly(72f, 84f, 80f, 87f, 72f, 91f)
                line(49f, 86f, 55f, 92f, 3.6f); line(55f, 92f, 66f, 81f, 3.6f)
                person(88f, 87f)
            }
            3 -> { // أعمدة بتكبر وسهم بيترسم ونجمة
                line(3f, 97f, 97f, 97f, 2.4f)
                for (k in 0..3) { layer = k + 1; rect(8f + k * 23, 76f - k * 14, 23f + k * 23, 93f, 3.5f) }
                layer = 5; line(8f, 60f, 32f, 42f, 4f); line(32f, 42f, 50f, 48f, 4f); line(50f, 48f, 82f, 18f, 4f); poly(70f, 12f, 90f, 10f, 88f, 30f)
                layer = 6; poly(20f, 4f, 24f, 14f, 34f, 15f, 26f, 21f, 29f, 31f, 20f, 25f, 11f, 31f, 14f, 21f, 6f, 15f, 16f, 14f)
            }
            4 -> { // جرس بيرن
                layer = 1; disc(50f, 16f, 6f)
                poly(50f, 16f, 65f, 22f, 72f, 35f, 75f, 56f, 85f, 72f, 15f, 72f, 25f, 56f, 28f, 35f, 35f, 22f)
                rect(13f, 70f, 87f, 78f, 3.5f); disc(50f, 87f, 8f)
                line(38f, 36f, 34f, 56f, 3f, true)
                layer = 2; line(14f, 28f, 9f, 46f, 3.5f); line(86f, 28f, 91f, 46f, 3.5f)
                layer = 3; line(5f, 20f, -2f, 50f, 3.5f); line(95f, 20f, 102f, 50f, 3.5f)
                layer = 4; disc(77f, 20f, 11f); line(77f, 15f, 77f, 25f, 3f, true)
            }
            else -> {
                layer = 1
                ring(50f, 50f, 24f, 14f)
                for (k in 0..7) { val a = k * PI.toFloat() / 4; line(50 + cos(a) * 30, 50 + sin(a) * 30, 50 + cos(a) * 42, 50 + sin(a) * 42, 11f) }
            }
        }
    }

    private fun ease(v: Float) = v.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    /** رايح جاي: وقفة، يتقدّم، وقفة، ويرجع بالعكس. */
    fun progress(seconds: Float): Float {
        val s = seconds.coerceAtLeast(0f) % 11f
        return if (s < 5f) ((s - .4f) / 4f).coerceIn(0f, 1f) else ((10.6f - s) / 4f).coerceIn(0f, 1f)
    }

    /** مكان الذرّة عند التقدّم [p]. بيكتب في [out] ويرجّع false لو لسه مخفية. */
    fun move(n: Int, part: Int, p: Float, seed: Float, x: Float, y: Float, clock: Float, out: FloatArray): Boolean {
        out[0] = x; out[1] = y
        /** الذرّة تطير من نقطة البداية لمكانها ما بين [a] و[b]. */
        fun appear(a: Float, b: Float, fx: Float, fy: Float): Boolean {
            val k = ease((p - a - seed * (b - a) * .45f) / ((b - a) * .55f))
            out[0] = fx + (out[0] - fx) * k; out[1] = fy + (out[1] - fy) * k
            return k > .02f
        }
        fun turn(cx: Float, cy: Float, a: Float) {
            val dx = out[0] - cx; val dy = out[1] - cy
            out[0] = cx + dx * cos(a) - dy * sin(a); out[1] = cy + dx * sin(a) + dy * cos(a)
        }
        return when (n) {
            0 -> when (part) {
                1 -> { // زرار التشغيل يتفرد ويختفي
                    val k = ease((p - .08f) / .2f)
                    out[0] = 50 + (x - 50) * (1 + k * 1.6f); out[1] = 55 + (y - 55) * (1 + k * 1.6f); k < .7f + seed * .3f
                }
                2 -> appear(.22f, .42f, 22f, 43f)
                3 -> appear(.36f, .6f, 22f, 58f)
                4 -> appear(.52f, .74f, 22f, 72f)
                5 -> appear(.66f, 1f, 50f + (seed - .5f) * 90, -20f)
                else -> true
            }
            1 -> when (part) {
                1 -> { out[1] += 36 * ease(p / .55f) + sin(clock * 3) * .6f; out[0] += sin(p * 9) * 2 * (1 - p); true }
                2 -> { // علامة الغلط تتحوّل صح
                    val k = ease((p - .65f - seed * .1f) / .22f)
                    val h = (seed * 7.3f) % 1f
                    val tx = if (h < .35f) 17 + h / .35f * 4 else 21 + (h - .35f) / .65f * 8
                    val ty = if (h < .35f) 64 + h / .35f * 4 else 68 - (h - .35f) / .65f * 9
                    out[0] += (tx + (x % 2f - 1) - out[0]) * k; out[1] += (ty + (y % 2f - 1) - out[1]) * k; true
                }
                else -> true
            }
            2 -> when (part) {
                1 -> appear(.02f, .2f, 80f, 21f)
                2 -> { // نقط الكتابة
                    out[1] -= max(0f, sin(clock * 7 - x * .2f)) * 4
                    p < .42f + seed * .06f && appear(.2f, .28f, 23f, 53f)
                }
                3 -> appear(.42f, .56f, 23f, 53f)
                4 -> appear(.52f, .66f, 36f, 45f)
                5 -> appear(.62f, .8f, 36f, 57f)
                6 -> appear(.8f, .98f, 80f, 87f)
                else -> true
            }
            3 -> when (part) {
                in 1..4 -> { val k = ease((p - (part - 1) * .13f) / .3f); out[1] = 93 - (93 - y) * (.08f + .92f * k); true }
                5 -> p > .35f + (x - 8) / 82 * .45f
                6 -> { turn(20f, 18f, (1 - p) * 4); appear(.82f, 1f, 82f, 18f) }
                else -> true
            }
            4 -> {
                val swing = sin(p * PI.toFloat() * 6) * .24f * sin(p * PI.toFloat())
                when (part) {
                    1 -> { turn(50f, 14f, swing); true }
                    2 -> appear(.15f, .45f, 50f, 45f)
                    3 -> appear(.4f, .7f, 50f, 45f)
                    4 -> appear(.7f, .95f, 77f, -10f)
                    else -> true
                }
            }
            else -> { turn(50f, 50f, clock * .7f); true }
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

    companion object { const val COUNT = 3400 }
}
