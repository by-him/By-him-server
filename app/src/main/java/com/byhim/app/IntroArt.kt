package com.byhim.app

import kotlin.math.*

/** مشاهد بيكسل آرت على شبكة 64×80. كوتلن صافي: كل بيكسل لون ARGB و0 يعني فاضي. */
class IntroArt {
    companion object { const val W = 64; const val H = 80 }

    val pixels = IntArray(W * H)
    private val layer = IntArray(W * H)
    private var dark = 0; private var deep = 0; private var mid = 0; private var light = 0; private var pale = 0
    private var ink = 0; private val white = -1

    private fun mix(a: Int, b: Int, k: Float): Int {
        fun p(s: Int) = (((a shr s and 255) * (1 - k) + (b shr s and 255) * k).toInt()) shl s
        return (0xFF shl 24) or p(16) or p(8) or p(0)
    }

    private fun dot(x: Int, y: Int, c: Int) { if (x in 0 until W && y in 0 until H) layer[y * W + x] = c }
    private fun rect(x: Int, y: Int, w: Int, h: Int, c: Int) { for (j in y until y + h) for (i in x until x + w) dot(i, j, c) }
    /** مستطيل أركانه مقصوصة بيكسل. */
    private fun box(x: Int, y: Int, w: Int, h: Int, c: Int) { rect(x + 1, y, w - 2, h, c); rect(x, y + 1, w, h - 2, c) }
    /** تدرّج رأسي بيكسلي (dithering) من [a] لـ[b]. */
    private fun shade(x: Int, y: Int, w: Int, h: Int, a: Int, b: Int) {
        for (j in 0 until h) for (i in 0 until w) {
            val k = j.toFloat() / max(h - 1, 1) * 3
            val level = min(3, k.toInt() + if (k % 1 > .5f && (i + j) % 2 == 0) 1 else 0)
            dot(x + i, y + j, mix(a, b, level / 3f))
        }
    }
    private fun disc(cx: Int, cy: Int, r: Int, c: Int) {
        for (j in -r..r) for (i in -r..r) if (i * i + j * j <= r * r + r / 2) dot(cx + i, cy + j, c)
    }
    private fun line(x0: Int, y0: Int, x1: Int, y1: Int, c: Int, t: Int = 1) {
        val n = max(max(abs(x1 - x0), abs(y1 - y0)), 1)
        for (k in 0..n) rect(x0 + ((x1 - x0) * k / n.toFloat()).roundToInt(), y0 + ((y1 - y0) * k / n.toFloat()).roundToInt(), t, t, c)
    }
    /** كل عنصر بياخد إطار غامق حواليه علشان ميلزقش في اللي وراه. */
    private fun part(outline: Boolean = true, draw: () -> Unit) {
        layer.fill(0); draw()
        for (y in 0 until H) for (x in 0 until W) {
            val k = y * W + x
            if (layer[k] != 0) pixels[k] = layer[k]
            else if (outline && ((x > 0 && layer[k - 1] != 0) || (x < W - 1 && layer[k + 1] != 0) ||
                    (y > 0 && layer[k - W] != 0) || (y < H - 1 && layer[k + W] != 0))) pixels[k] = ink
        }
    }
    private fun star(x: Int, y: Int, on: Int, c: Int) = part(false) {
        dot(x, y, c)
        if (on > 0) { dot(x - 1, y, c); dot(x + 1, y, c); dot(x, y - 1, c); dot(x, y + 1, c) }
        if (on > 1) { dot(x - 2, y, c); dot(x + 2, y, c); dot(x, y - 2, c); dot(x, y + 2, c) }
    }
    private fun check(x: Int, y: Int, c: Int) { line(x, y + 2, x + 2, y + 4, c); line(x + 2, y + 4, x + 6, y, c) }

    /** [f] رقم الكادر (10 في الثانية). كل الألوان درجات من لون الصفحة + أبيض. */
    fun draw(n: Int, color: Int, f: Int) {
        pixels.fill(0)
        val night = 0xFF07040F.toInt()
        ink = mix(color, night, .82f); dark = mix(color, night, .55f); deep = mix(color, night, .25f); mid = color
        light = mix(color, white, .45f); pale = mix(color, white, .8f)
        val bob = (sin(f * .2f) * 1.6f).roundToInt()
        val spots = intArrayOf(5, 5, 58, 9, 4, 44, 59, 52)
        for (k in 0..3) star(spots[k * 2], spots[k * 2 + 1], intArrayOf(0, 1, 2, 1)[(f / 3 + k) % 4], if (k % 2 == 0) white else pale)
        when (n) {
            0 -> study(f, bob)
            1 -> exam(f)
            2 -> chat(f)
            3 -> climb(f)
            4 -> rocket(f, bob)
            else -> building(f)
        }
    }

    // 0: قبعة تخرج طايرة فوق كتب ولابتوب شغال عليه المحاضرة
    private fun study(f: Int, bob: Int) {
        val y = 3 + bob
        part { shade(21, y + 11, 23, 10, deep, dark); box(23, y + 19, 19, 4, dark) }
        part {
            for (j in 0..8) rect(30 - j * 3, y + j, 4 + j * 6, 1, if (j < 3) pale else if (j < 6) light else mid)
            for (j in 0..7) rect(6 + j * 3, y + 9 + j, 52 - j * 6, 1, if (j < 2) deep else dark)
        }
        part(false) {
            val s = (sin(f * .3f) * 1.4f).roundToInt()
            line(32, y + 8, 51, y + 11, white); line(51, y + 11, 51 + s, y + 21, white); rect(49 + s, y + 21, 5, 6, pale)
        }
        part { box(12, 30, 40, 26, pale); shade(15, 33, 34, 20, deep, dark) }
        part {
            disc(32, 42, 6, white); for (j in -3..3) rect(30, 42 + j, 6 - abs(j) * 3 / 2, 1, mid)
            rect(17, 50, 30, 1, deep); rect(17, 50, 1 + f % 30, 1, white)
        }
        part { box(8, 56, 48, 4, light); rect(27, 56, 10, 1, deep) }
        fun book(x: Int, y: Int, w: Int, a: Int, b: Int) = part {
            shade(x, y, w, 8, a, b); rect(x + w - 8, y + 2, 8, 4, white); rect(x + w - 8, y + 4, 8, 1, pale); rect(x + 5, y, 3, 8, pale)
        }
        book(10, 62, 46, light, mid)
        book(6, 71, 50, mid, dark)
    }

    // 1: ورقة امتحان، وعدسة بتنزل على الغلطة فتصلحها
    private fun exam(f: Int) {
        val t = f % 70
        val lens = 30 + min(t, 24)
        val fixed = t > 30
        part { shade(8, 7, 44, 71, white, pale) }
        part { box(20, 3, 20, 9, mid); box(26, 1, 8, 5, light); rect(23, 7, 14, 2, pale) }
        part(false) { rect(14, 17, 32, 3, deep); rect(20, 22, 20, 2, light) }
        for (k in 0..4) {
            val y = 29 + k * 10
            val wrong = k == 2 && !fixed
            part {
                box(12, y, 8, 8, if (wrong) dark else mid)
                if (wrong) { line(14, y + 2, 17, y + 5, white); line(17, y + 2, 14, y + 5, white) } else check(13, y + 1, white)
            }
            part(false) { rect(23, y + 1, 23, 2, deep); rect(23, y + 5, 15 + k * 3 % 7, 2, light) }
        }
        part {
            line(49, lens + 8, 57, lens + 16, dark, 4)
            disc(42, lens, 12, mid); disc(42, lens, 9, pale)
            if (fixed) { line(37, lens, 41, lens + 4, deep, 2); line(41, lens + 4, 46, lens - 3, deep, 2) }
            else rect(37, lens - 1, 11, 3, dark)
            line(36, lens - 3, 39, lens - 6, white, 2)
        }
    }

    // 2: شات: الطالب يسأل، JIN يكتب ويرد، الطالب يفهم
    private fun chat(f: Int) {
        val t = f % 80
        val got = t > 52
        fun face(x: Int, y: Int) = part {
            disc(x + 8, y + 8, 9, mid)
            box(x + 3, y + 5, 11, 10, pale); rect(x + 3, y + 3, 11, 4, dark); rect(x + 2, y + 5, 2, 6, dark)
            rect(x + 5, y + 9, 2, 2, ink); rect(x + 10, y + 9, 2, 2, ink)
            if (got) rect(x + 6, y + 12, 5, 1, ink) else rect(x + 7, y + 12, 3, 2, ink)
        }
        fun robot(x: Int, y: Int) {
            part { rect(x + 8, y - 3, 2, 4, light); disc(x + 8, y - 4, 2, if (t in 14..34 && f % 4 < 2) white else light) }
            part {
                rect(x - 2, y + 5, 3, 7, mid); rect(x + 17, y + 5, 3, 7, mid)
                box(x, y, 18, 17, pale); box(x + 2, y + 3, 14, 11, ink)
                val eye = if (t % 23 < 2) 1 else 3
                rect(x + 4, y + 8 - eye, 3, eye, white); rect(x + 11, y + 8 - eye, 3, eye, white)
                if (t in 34..52 && f % 4 < 2) rect(x + 7, y + 10, 4, 2, light) else rect(x + 6, y + 11, 6, 1, light)
            }
        }
        face(2, 9)
        if (t > 3) part {
            box(23, 6, 39, 22, white); line(21, 19, 23, 17, white, 2)
            for (k in 0..2) rect(28, 11 + k * 5, min((t - 4) * 3, intArrayOf(29, 22, 16)[k]).coerceAtLeast(0), 2, if (k == 2) light else mid)
        }
        robot(43, 36)
        if (t > 14) part {
            box(2, 34, 37, 28, mid); line(39, 46, 41, 48, mid, 2)
            if (t < 34) for (k in 0..2) box(11 + k * 7, if ((f / 2) % 3 == k) 45 else 47, 5, 5, white)
            else for (k in 0..4) rect(6, 38 + k * 5, min((t - 34 - k * 3) * 4, intArrayOf(29, 24, 28, 19, 12)[k]).coerceAtLeast(0), 2, if (k % 2 == 0) white else pale)
        }
        face(2, 63)
        if (got) {
            part { box(23, 66, 27, 13, white); line(21, 72, 23, 72, white, 2); for (k in 0..1) { line(29 + k * 9, 72, 32 + k * 9, 75, mid, 2); line(32 + k * 9, 75, 36 + k * 9, 69, mid, 2) } }
            star(56, 70, f / 2 % 3, white)
        }
    }

    // 3: أعمدة المستوى، وشخصية بتنط عليها لحد العلم
    private fun climb(f: Int) {
        val heights = intArrayOf(14, 24, 35, 45)
        for (k in 0..3) part {
            val x = 3 + k * 15
            shade(x, 78 - heights[k], 13, heights[k], if (k % 2 == 0) light else mid, dark)
            rect(x, 78 - heights[k], 13, 3, pale)
            for (j in 0 until heights[k] / 9) box(x + 4, 78 - heights[k] + 7 + j * 8, 5, 3, deep)
        }
        val t = f % 56
        val s = min(t / 10, 3)
        val jump = if (s < 3 && t % 10 >= 4) t % 10 - 3 else 0 // 1..6
        val x = 4 + s * 15 + jump * 5 / 2
        val from = 78 - heights[s]; val to = 78 - heights[min(s + 1, 3)]
        val y = from + (to - from) * jump / 6 - 16 - (sin(jump / 6f * PI.toFloat()) * 8).roundToInt()
        part { rect(60, 3, 2, 25, pale) }
        part { val w = if (f % 6 < 3) 0 else 1; rect(48, 4 + w, 12, 4, white); rect(49, 8 + w, 11, 4, pale) }
        part { box(x, y, 11, 9, pale); rect(x, y, 11, 3, dark); rect(x + 3, y + 4, 2, 2, ink); rect(x + 7, y + 4, 2, 2, ink) }
        part { box(x + 1, y + 9, 9, 5, mid); rect(x + 2, y + 14, 3, 2, ink); rect(x + 6, y + 14, 3, 2, ink) }
        if (s == 3) for (k in 0..5) star(6 + k * 8, 6 + (k * 11 + t) % 18, k % 3, if (k % 2 == 0) white else pale)
    }

    // 4: صاروخ التحديث
    private fun rocket(f: Int, bob: Int) {
        for (k in 0..9) part(false) { rect((k * 17 + 5) % 62, (k * 19 + f * (2 + k % 2)) % 74, 1, 3 + k % 4, pale) }
        val y = 3 + bob
        part { for (j in 0 until 18 + f % 3 * 3) { val w = max(1, 8 - j / 3); rect(32 - w, y + 52 + j, w * 2, 1, if (j < 5) white else if (j < 11) light else mid) } }
        part { for (j in 0..17) { rect(19 - j / 2, y + 32 + j, 5 + j / 2, 1, mid); rect(40, y + 32 + j, 5 + j / 2, 1, deep) } }
        part {
            for (j in 0..51) {
                val w = if (j < 20) 1 + (sin(j / 20f * PI.toFloat() / 2) * 11).roundToInt() else 12
                rect(32 - w, y + j, w, 1, if (j < 13) light else white)
                rect(32, y + j, w, 1, if (j < 13) mid else pale)
            }
        }
        part { disc(31, y + 25, 8, mid); disc(31, y + 25, 5, dark); line(28, y + 24, 30, y + 22, white, 2) }
        part(false) { rect(20, y + 40, 24, 3, mid); rect(31, y + 45, 2, 6, deep) }
        part { box(24, y + 51, 16, 3, dark) }
    }

    // لسه في البناء: ونش بينزّل طوبة
    private fun building(f: Int) {
        val drop = min(f % 40, 28)
        part { rect(8, 6, 6, 72, mid); rect(8, 6, 48, 4, mid); line(14, 24, 30, 11, deep, 2); for (k in 0..7) rect(10, 14 + k * 8, 2, 3, dark) }
        part { rect(46, 10, 1, 12 + drop, pale) }
        part { shade(39, 22 + drop, 16, 11, light, mid) }
        for (k in 0..2) part { shade(19 + k * 3, 66 - k * 11, 18, 10, white, light) }
        part { rect(3, 76, 58, 3, deep) }
    }
}
