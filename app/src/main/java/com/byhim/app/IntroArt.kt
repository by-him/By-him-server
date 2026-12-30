package com.byhim.app

import kotlin.math.*

/** مشاهد بيكسل آرت على شبكة 48×56. كوتلن صافي: كل بيكسل لون ARGB و0 يعني فاضي. */
class IntroArt {
    companion object { const val W = 48; const val H = 56 }

    val pixels = IntArray(W * H)
    private val layer = IntArray(W * H)
    private var dark = 0; private var deep = 0; private var mid = 0; private var light = 0; private var pale = 0
    private val ink = 0xFF120B26.toInt(); private val white = -1
    private val gold = 0xFFFFD23F.toInt(); private val amber = 0xFFE8920C.toInt()
    private val skin = 0xFFFFC9A0.toInt(); private val hair = 0xFF4A2A22.toInt()
    private val good = 0xFF35D07F.toInt(); private val bad = 0xFFFF4D5E.toInt()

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

    /** [f] رقم الكادر (10 في الثانية). */
    fun draw(n: Int, color: Int, f: Int) {
        pixels.fill(0)
        dark = mix(color, ink, .62f); deep = mix(color, ink, .3f); mid = color
        light = mix(color, white, .45f); pale = mix(color, white, .82f)
        val bob = (sin(f * .2f) * 1.6f).roundToInt()
        val spots = intArrayOf(4, 6, 43, 4, 3, 40, 44, 34)
        for (k in 0..3) star(spots[k * 2], spots[k * 2 + 1], intArrayOf(0, 1, 2, 1)[(f / 3 + k) % 4], if (k % 2 == 0) white else gold)
        when (n) {
            0 -> study(f, bob)
            1 -> exam(f)
            2 -> chat(f, bob)
            3 -> climb(f)
            4 -> rocket(f, bob)
            else -> building(f)
        }
    }

    // 0: كتب + لمبة + قبعة تخرج طايرة
    private fun study(f: Int, bob: Int) {
        fun book(x: Int, y: Int, w: Int, a: Int, b: Int) = part {
            shade(x, y, w, 8, a, b); rect(x + w - 6, y + 2, 6, 4, white); rect(x + w - 6, y + 4, 6, 1, pale); rect(x + 4, y, 2, 8, gold)
        }
        part { rect(3, 52, 42, 3, deep) }
        book(6, 43, 37, light, mid)
        book(9, 34, 32, white, light)
        book(7, 25, 33, mid, dark)
        part { // قلم
            val x = 43; shade(x, 27, 3, 14, gold, amber); rect(x, 24, 3, 3, bad); rect(x, 41, 3, 2, skin); dot(x + 1, 43, ink)
        }
        val y = 8 + bob
        part { shade(15, y + 7, 18, 7, deep, dark); rect(17, y + 14, 14, 1, dark) }
        part {
            for (j in 0..5) rect(23 - j * 3, y + j, 2 + j * 6, 1, if (j < 3) light else mid)
            for (j in 0..4) rect(11 + j * 3, y + 6 + j, 26 - j * 6, 1, deep)
        }
        part(false) {
            val s = (sin(f * .3f) * 1.4f).roundToInt()
            line(24, y + 5, 37, y + 8, gold); line(37, y + 8, 37 + s, y + 15, gold); rect(36 + s, y + 15, 3, 4, amber)
        }
    }

    // 1: ورقة امتحان، عدسة بتنزل على الغلطة فتتصلح
    private fun exam(f: Int) {
        val t = f % 60
        val lens = 16 + min(t, 23)
        val fixed = t > 30
        part { shade(8, 5, 30, 48, white, pale); rect(33, 5, 5, 5, 0) }
        part { rect(33, 6, 4, 4, light) }
        part { box(16, 2, 14, 6, gold); rect(20, 3, 6, 2, amber) }
        for (k in 0..3) {
            val y = 13 + k * 10
            val wrong = k == 2
            part {
                box(11, y, 7, 7, if (wrong && !fixed) bad else good)
                if (wrong && !fixed) { line(13, y + 2, 15, y + 4, white); line(15, y + 2, 13, y + 4, white) }
                else { line(12, y + 3, 13, y + 4, white); line(13, y + 4, 16, y + 1, white) }
            }
            part(false) { rect(21, y + 1, 13, 2, mid); rect(21, y + 4, 9, 2, light) }
        }
        part {
            line(36, lens + 12, 42, lens + 18, deep, 3)
            disc(31, lens + 7, 8, gold); disc(31, lens + 7, 6, if (fixed) mix(good, white, .7f) else pale)
            if (fixed) check(28, lens + 5, good) else rect(28, lens + 6, 7, 2, bad)
            rect(27, lens + 3, 2, 2, white)
        }
        if (t > 32) for (k in 0..3) star(intArrayOf(6, 41, 40, 5)[k], intArrayOf(20, 14, 46, 50)[k], (t / 2 + k) % 3, gold)
    }

    // 2: شات بين طالب و JIN الروبوت
    private fun chat(f: Int, bob: Int) {
        val t = f % 70
        val got = t > 48
        // الروبوت فوق يمين
        val r = bob / 2
        part { rect(36, 3 + r, 2, 5, pale); disc(36, 2 + r, 2, if (t in 14..30 && f % 4 < 2) bad else gold) }
        part { rect(25, 11 + r, 3, 7, mid); rect(45, 11 + r, 3, 7, mid) }
        part {
            box(28, 7 + r, 17, 16, pale); box(30, 10 + r, 13, 10, ink)
            val eye = if (t % 23 < 2) 1 else 3
            val e = 0xFF5CF2FF.toInt()
            rect(32, 12 + r + (3 - eye), 3, eye, e); rect(38, 12 + r + (3 - eye), 3, eye, e)
            if (t in 30..48 && f % 4 < 2) rect(34, 17 + r, 5, 2, e) else rect(34, 18 + r, 5, 1, e)
        }
        part { box(31, 24 + r, 11, 6, light); rect(35, 26 + r, 3, 2, gold) }
        // الطالب تحت شمال
        part { box(3, 45, 18, 11, mid); rect(10, 45, 4, 3, skin); rect(5, 49, 1, 7, light); rect(18, 49, 1, 7, light) }
        part {
            box(5, 30, 14, 15, skin); rect(5, 30, 14, 4, hair); rect(4, 32, 3, 7, hair); dot(16, 34, hair); rect(7, 28, 10, 2, hair)
            rect(8, 37, 2, if (t % 29 < 2) 1 else 2, ink); rect(14, 37, 2, if (t % 29 < 2) 1 else 2, ink)
            if (got) { rect(10, 42, 4, 1, ink); dot(9, 41, ink); dot(14, 41, ink) } else rect(11, 41, 2, 2, ink)
        }
        // سؤال الطالب
        if (t > 3) part {
            box(2, 8, 20, 16, white); line(9, 24, 9, 27, white, 2)
            if (got) { disc(12, 14, 4, gold); rect(10, 19, 5, 2, amber); dot(11, 13, white) }
            else { rect(9, 11, 6, 2, deep); rect(13, 12, 2, 4, deep); rect(11, 15, 3, 2, deep); rect(11, 17, 2, 2, deep); rect(11, 20, 2, 2, deep) }
        }
        // رد JIN
        if (t > 14) part {
            box(24, 34, 22, 18, pale); line(36, 31, 36, 34, pale, 2)
            if (t < 30) for (k in 0..2) rect(28 + k * 6, if ((f / 2) % 3 == k) 40 else 42, 3, 3, mid)
            else {
                for (k in 0..2) rect(27, 37 + k * 4, min((t - 30 - k * 5) * 3, intArrayOf(16, 12, 14)[k]).coerceAtLeast(0), 2, if (k == 0) dark else mid)
                if (t > 46) check(36, 46, good)
            }
        }
    }

    // 3: أعمدة المستوى، وشخصية بتنط عليها لحد العلم
    private fun climb(f: Int) {
        val heights = intArrayOf(10, 18, 26, 33)
        for (k in 0..3) part {
            val x = 3 + k * 11
            shade(x, 54 - heights[k], 9, heights[k], if (k % 2 == 0) white else pale, mid)
            rect(x, 54 - heights[k], 9, 2, gold)
        }
        val t = f % 48
        val step = min(t / 9, 3)
        val jump = if (step < 3 && t % 9 >= 4) t % 9 - 3 else 0 // 1..5
        val x = 4 + step * 11 + jump * 2
        val from = 54 - heights[step]
        val to = 54 - heights[min(step + 1, 3)]
        val ground = from + (to - from) * jump / 5
        val y = ground - 11 - (sin(jump / 5f * PI.toFloat()) * 6).roundToInt()
        part { rect(44, 1, 2, 20, pale) }
        part { val w = if (f % 6 < 3) 0 else 1; rect(36, 2 + w, 8, 3, bad); rect(37, 5 + w, 7, 3, bad) }
        part { box(x, y, 7, 6, skin); rect(x, y, 7, 2, hair); dot(x + 2, y + 3, ink); dot(x + 5, y + 3, ink) }
        part { rect(x + 1, y + 6, 5, 3, dark); rect(x + 1, y + 9, 2, 2, ink); rect(x + 4, y + 9, 2, 2, ink) }
        if (t > 30) for (k in 0..4) star(6 + k * 7, 8 + (k * 7 + t) % 14, k % 2, if (k % 2 == 0) gold else white)
    }

    // 4: صاروخ التحديث ونجوم بتجري
    private fun rocket(f: Int, bob: Int) {
        for (k in 0..7) part(false) { rect((k * 17 + 5) % 46, (k * 13 + f * (1 + k % 2)) % 52, 1, 2 + k % 3, white) }
        val y = 5 + bob
        part {
            val tall = 9 + f % 3 * 2
            for (j in 0 until tall) { val w = max(1, 6 - j / 2); rect(24 - w, y + 36 + j, w * 2, 1, if (j < 3) gold else if (j < 7) amber else bad) }
        }
        part { for (j in 0..11) { rect(14 - j / 2, y + 23 + j, 4 + j / 2, 1, mid); rect(30, y + 23 + j, 4 + j / 2, 1, deep) } }
        part {
            for (j in 0..35) {
                val w = if (j < 14) 1 + (sin(j / 14f * PI.toFloat() / 2) * 8).roundToInt() else 9
                rect(24 - w, y + j, w, 1, if (j < 9) light else white)
                rect(24, y + j, w, 1, if (j < 9) mid else pale)
            }
        }
        part { disc(23, y + 18, 5, gold); disc(23, y + 18, 3, mix(mid, white, .25f)); rect(21, y + 16, 2, 2, white) }
        part(false) { rect(15, y + 28, 18, 3, mid); rect(23, y + 32, 2, 4, deep) }
    }

    // لسه في البناء: ونش بينزّل طوبة
    private fun building(f: Int) {
        val drop = min(f % 40, 24)
        part { rect(6, 6, 4, 48, gold); rect(6, 6, 36, 3, gold); line(10, 18, 22, 9, amber, 2) }
        part { rect(34, 9, 1, 8 + drop, ink) }
        part { shade(29, 17 + drop, 12, 8, light, mid) }
        for (k in 0..2) part { shade(14 + k * 2, 46 - k * 8, 12, 7, white, light) }
        part { rect(3, 53, 42, 3, deep) }
    }
}
