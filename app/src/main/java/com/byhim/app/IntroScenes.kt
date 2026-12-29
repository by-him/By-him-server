package com.byhim.app

import kotlin.math.*

/** مشاهد المقدمة على شبكة 60×60 نقطة، من غير أي حاجة من Android. t من 0 لـ1 وبتتكرر. */
class Grid {
    val px = IntArray(SIZE * SIZE)
    private fun dot(x: Int, y: Int, c: Int) { if (x in 0 until SIZE && y in 0 until SIZE) px[y * SIZE + x] = c }
    private inline fun fill(c: Int, inside: (Float, Float) -> Boolean) {
        for (y in 0 until SIZE) for (x in 0 until SIZE) if (inside(x + .5f, y + .5f)) dot(x, y, c)
    }
    fun box(x: Float, y: Float, w: Float, h: Float, c: Int, r: Float = 0f) = fill(c) { a, b ->
        a >= x && a <= x + w && b >= y && b <= y + h &&
            hypot(max(max(x + r - a, a - (x + w - r)), 0f), max(max(y + r - b, b - (y + h - r)), 0f)) <= r + .01f
    }
    fun disc(x: Float, y: Float, r: Float, c: Int) = fill(c) { a, b -> hypot(a - x, b - y) <= r }
    fun ring(x: Float, y: Float, r: Float, w: Float, c: Int) = fill(c) { a, b -> abs(hypot(a - x, b - y) - r) <= w / 2 }
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, w: Float, c: Int) = fill(c) { a, b ->
        val dx = x2 - x1; val dy = y2 - y1
        val k = (((a - x1) * dx + (b - y1) * dy) / max(dx * dx + dy * dy, .001f)).coerceIn(0f, 1f)
        hypot(a - x1 - dx * k, b - y1 - dy * k) <= w / 2
    }
    fun star(x: Float, y: Float, r: Float, c: Int) { if (r >= .8f) { line(x - r, y, x + r, y, 1f, c); line(x, y - r, x, y + r, 1f, c) } }
    fun check(x: Float, y: Float, c: Int) { line(x - 4, y, x - 1, y + 3, 2.2f, c); line(x - 1, y + 3, x + 5, y - 4, 2.2f, c) }

    companion object {
        const val SIZE = 60
        private const val WHITE = -1
        private val GREY = 0xFFB8C0E0.toInt(); private val INK = 0xFF241D4A.toInt(); private val GOLD = 0xFFFFD23F.toInt()
        private val MINT = 0xFF3DF5B0.toInt(); private val GREEN = 0xFF12A36D.toInt(); private val PINK = 0xFFFF5C9A.toInt()
        private val SKY = 0xFF4FD8FF.toInt(); private val BLUE = 0xFF2A7BD8.toInt(); private val LILAC = 0xFFB89BFF.toInt()
        private val SKIN = 0xFFFFC9A3.toInt(); private val ORANGE = 0xFFFF8A3D.toInt()

        private fun ease(v: Float) = v.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        private fun seg(t: Float, a: Float, b: Float) = ease((t - a) / (b - a))
        private fun wave(t: Float, times: Int, shift: Float = 0f) = sin(t * times * 2 * PI.toFloat() + shift)
        private fun mixf(a: Float, b: Float, k: Float) = a + (b - a) * k

        fun frame(n: Int, t: Float): IntArray = Grid().apply {
            when (n) {
                0 -> { // المحاضرة والامتحان والمستوى بيدخلوا الملف واحد ورا التاني
                    box(8f, 31f, 18f, 6f, BLUE, 2f); box(8f, 34f, 44f, 22f, BLUE, 3f)
                    val starts = floatArrayOf(2f, 3f, 23f, 0f, 42f, 4f)
                    for (k in 0..2) {
                        val go = seg(t, .12f + k * .2f, .34f + k * .2f)
                        if (go >= .99f) continue
                        val x = mixf(starts[k * 2], 22f, go); val y = mixf(starts[k * 2 + 1] + wave(t, 2, k * 2f) * 1.5f, 36f, go)
                        box(x, y, 16f, 17f, WHITE, 3f)
                        when (k) {
                            0 -> { disc(x + 8, y + 8.5f, 5.5f, PINK); line(x + 7, y + 6, x + 10, y + 8.5f, 2f, WHITE); line(x + 7, y + 11, x + 10, y + 8.5f, 2f, WHITE) }
                            1 -> { for (j in 0..2) { box(x + 3, y + 3 + j * 4.5f, 2f, 2f, GREEN); box(x + 7, y + 3 + j * 4.5f, 6f, 2f, GREY) } }
                            else -> for (j in 0..2) box(x + 3 + j * 4, y + 11 - j * 3, 3f, 4f + j * 3, LILAC)
                        }
                    }
                    box(6f, 41f, 48f, 17f, SKY, 4f)
                    if (t > .78f) { disc(30f, 49.5f, 7f * seg(t, .78f, .86f), WHITE); if (t > .84f) check(30f, 49f, GREEN) }
                    else box(22f, 47f, 16f, 3f, WHITE, 1f)
                    box(10f, 58f, 40f, 1.5f, GREY, .7f)
                    star(53f, 30f, 3f * wave(t, 2), GOLD); star(5f, 27f, 3f * wave(t, 3, 1f), WHITE)
                }
                1 -> { // عدسة بتدوّر في الورقة، تلاقي الغلطة، وتتصلح
                    box(9f, 3f, 38f, 53f, WHITE, 4f); box(19f, 1f, 18f, 6f, PINK, 2f)
                    val fixed = seg(t, .68f, .76f)
                    for (k in 0..3) {
                        val y = 14f + k * 11
                        box(22f, y - 2, 19f, 2f, GREY); box(22f, y + 2, 12f, 2f, GREY)
                        if (k != 2) check(15f, y, GREEN)
                        else if (fixed > .5f) check(15f, y, GREEN)
                        else { line(12f, y - 3, 18f, y + 3, 2.2f, PINK); line(18f, y - 3, 12f, y + 3, 2.2f, PINK) }
                    }
                    if (t in .45f.. .68f) ring(15f, 36f, 6f + wave(t, 10), 1.6f, ORANGE)
                    val y = if (t < .45f) mixf(12f, 36f, seg(t, 0f, .45f)) else mixf(36f, 12f, seg(t, .8f, 1f))
                    val x = 36f + wave(t, 2) * 7 * (1 - seg(t, .35f, .45f)) - 9 * seg(t, .35f, .45f) * (1 - seg(t, .8f, 1f))
                    line(x + 7, y + 7, x + 17, y + 17, 5f, ORANGE); ring(x, y, 10f, 3f, INK); line(x - 6, y - 3, x - 3, y - 6, 1.6f, SKY)
                }
                2 -> { // الطالب يسأل، JIN يرد، والفكرة تنور
                    box(1f, 58f, 58f, 1.5f, GREY, .7f)
                    disc(12f, 39f, 8f, SKIN); box(3f, 49f, 18f, 11f, BLUE, 6f); box(4f, 30f, 16f, 5f, INK, 2f)
                    disc(9f, 39f, 1.2f, INK); disc(15f, 39f, 1.2f, INK)
                    if (t > .7f) line(9f, 43f, 15f, 43f, 1.4f, INK) else disc(12f, 43.5f, 1.3f, INK)
                    val y = 36f + wave(t, 2) * 1.5f
                    line(47f, y - 7, 47f, y - 12, 1.5f, GREY); disc(47f, y - 13, 2.2f, if (t * 8 % 1 < .5f) PINK else GOLD)
                    box(36f, y - 7, 22f, 18f, MINT, 6f); box(39f, y - 3, 16f, 9f, INK, 3f); box(40f, y + 13, 14f, 10f, GREEN, 4f)
                    val blink = t in .2f.. .24f || t in .8f.. .84f
                    box(42f, y, 3f, if (blink) 1f else 3f, SKY); box(49f, y, 3f, if (blink) 1f else 3f, SKY)
                    if (t < .45f) { // السؤال رايح
                        val k = seg(t, .1f, .42f); val x = mixf(13f, 42f, k); val by = 19f - sin(k * PI.toFloat()) * 9
                        disc(x, by, 9f * seg(t, 0f, .1f), WHITE)
                        if (t > .07f) { line(x - 3, by - 3, x, by - 5, 2f, PINK); line(x, by - 5, x + 3, by - 2, 2f, PINK); line(x + 3, by - 2, x, by + 1, 2f, PINK); disc(x, by + 5, 1.3f, PINK) }
                    } else if (t < .7f) { // JIN بيشرح
                        val k = seg(t, .52f, .7f); val x = mixf(44f, 15f, k)
                        box(x - 11, 9f, 22f, 14f, WHITE, 6f)
                        for (j in 0..2) disc(x - 6 + j * 6, 16f + wave(t, 12, -j * 1.2f) * 1.5f, 1.8f, BLUE)
                    } else { // فهمت
                        val g = seg(t, .7f, .78f) * (1 - seg(t, .95f, 1f))
                        disc(13f, 14f, 8f * g, GOLD); if (g > .9f) { box(10f, 22f, 7f, 4f, GREY, 1f)
                            for (j in 0 until 7) { val a = PI.toFloat() * (j / 6f + 1); line(13 + cos(a) * 11, 14 + sin(a) * 11, 13 + cos(a) * 14, 14 + sin(a) * 14, 1.4f, WHITE) } }
                    }
                }
                3 -> { // الطالب بيطلع السلم مادة مادة لحد العلم
                    box(1f, 58f, 58f, 1.5f, GREY, .7f)
                    val colors = intArrayOf(SKY, LILAC, PINK, GOLD)
                    for (k in 0..3) { box(3f + k * 14, 47f - k * 9, 13f, 11f + k * 9, colors[k], 2f); box(4f + k * 14, 48f - k * 9, 11f, 2f, WHITE) }
                    val s = (t / .2f).coerceAtMost(3f); val k = s.toInt().coerceAtMost(2); val j = if (s >= 3f) 1f else ease((s - k - .35f) / .65f)
                    val x = 10f + 14 * (k + j); val y = 47f - 9 * (k + j) - sin(j * PI.toFloat()) * 7
                    disc(x, y - 13, 3.8f, SKIN); line(x, y - 9, x, y - 4, 4f, WHITE)
                    line(x, y - 4, x - 3, y - 1, 1.8f, WHITE); line(x, y - 4, x + 3, y - 1, 1.8f, WHITE)
                    val up = if (t > .65f) 5f else 0f
                    line(x, y - 8, x - 4, y - 6 - up, 1.6f, WHITE); line(x, y - 8, x + 4, y - 6 - up, 1.6f, WHITE)
                    line(46f, 22f, 46f, 3f, 1.6f, WHITE)
                    for (i in 0..9) box(36f + i, 4f + wave(t, 3, i * .7f) * 1.2f, 1f, 7f, MINT)
                    if (t > .65f) { star(28f, 8f, 4f * abs(wave(t, 3)), GOLD); star(20f, 17f, 3f * abs(wave(t, 3, 1.5f)), WHITE); star(9f, 6f, 3f * abs(wave(t, 4)), PINK) }
                }
                4 -> { // صاروخ النسخة الجديدة طالع
                    for (k in 0..9) { val x = (k * 23 + 5) % 58 + 1f; val y = (k * 17 + t * 60 * (1 + k % 2)) % 60; line(x, y, x, y + 1 + k % 3, 1f, if (k % 3 == 0) GOLD else GREY) }
                    val x = 30f + wave(t, 6) * .6f; val y = wave(t, 2) * 1.5f - 2f
                    val f = 6f + wave(t, 12) * 2
                    line(x, y + 42, x, y + 46 + f, 8f, ORANGE); line(x, y + 42, x, y + 42 + f * .7f, 4f, GOLD)
                    line(x - 8, y + 30, x - 15, y + 44, 5f, PINK); line(x + 8, y + 30, x + 15, y + 44, 5f, PINK)
                    box(x - 9, y + 4, 18f, 39f, WHITE, 9f); box(x - 6, y + 41, 12f, 3f, GREY)
                    disc(x, y + 18, 6f, BLUE); disc(x, y + 18, 3.8f, SKY); disc(x - 1.5f, y + 16.5f, 1.2f, WHITE)
                    box(x - 9, y + 29, 18f, 3f, PINK)
                    disc(49f, 11f, 7f + wave(t, 4) * .7f, PINK); line(49f, 7f, 49f, 12f, 2f, WHITE); disc(49f, 15.5f, 1.2f, WHITE)
                }
                else -> { // ونش بيركّب أدوار المبنى
                    box(3f, 4f, 4f, 53f, GOLD); box(3f, 4f, 48f, 3f, GOLD); line(5f, 17f, 17f, 6f, 1.5f, GOLD)
                    for (k in 0..7) box(3f, 9f + k * 6, 4f, 1f, INK)
                    val s = (t * 5).toInt().coerceAtMost(4); val j = t * 5 - s
                    for (k in 0..3) if (k < s) floor(k, 45f - k * 9, t)
                    if (s < 4) { val y = mixf(12f, 45f - s * 9, ease(j / .8f)); line(34f, 7f, 34f, y, 1f, GREY); floor(s, y, t) }
                    else { star(34f, 10f, 4f * abs(wave(t, 5)), WHITE); star(52f, 18f, 3f * abs(wave(t, 5, 2f)), MINT); star(15f, 24f, 3f * abs(wave(t, 4)), GOLD) }
                    box(1f, 56f, 58f, 2f, GREY)
                }
            }
        }.px

        private fun Grid.floor(k: Int, y: Float, t: Float) {
            box(21f, y, 27f, 8f, if (k % 2 == 0) SKY else LILAC, 1f)
            for (i in 0..3) box(24f + i * 6, y + 2, 3f, 4f, if ((i + k + (t * 10).toInt()) % 3 == 0) GOLD else INK)
        }
    }
}
