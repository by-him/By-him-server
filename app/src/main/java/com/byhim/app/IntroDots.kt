package com.byhim.app

import android.graphics.*
import kotlin.math.*
import kotlin.random.Random

/** بيكسل آرت: كل رسمة 32×32 وبتتحرك 12 فريم في الثانية، ولفّتها 4 ثواني. */
class IntroDots(@Suppress("UNUSED_PARAMETER") face: Typeface) {
    private class Cell(val x: Int, val y: Int, val color: Int)
    private val scenes = HashMap<Int, List<List<Cell>>>()
    private val paint = Paint() // من غير تنعيم علشان البيكسل يبقى حاد
    private val px = FloatArray(1024); private val py = FloatArray(1024)
    private val fromX = FloatArray(1024); private val fromY = FloatArray(1024)
    private var shownCount = 0; private var fromCount = 0; private var lastScene = -1
    private var shake = 0f

    private fun c(s: String) = Color.parseColor("#$s")
    private val white = c("FFFFFF"); private val grey = c("B8C0E0"); private val ink = c("1B1636")
    private val gold = c("FFD23F"); private val amber = c("E89A12"); private val mint = c("3DF5B0")
    private val green = c("12A36D"); private val pink = c("FF5C9A"); private val red = c("D62F5E")
    private val sky = c("4FD8FF"); private val blue = c("2A7BD8"); private val lilac = c("B89BFF")

    fun scatter(force: Float) { shake = force / 12f }

    private inner class Pen(val canvas: Canvas) {
        private val p = Paint()
        fun box(x: Int, y: Int, w: Int, h: Int, color: Int) {
            p.color = color; canvas.drawRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat(), p)
        }
        fun disc(x: Int, y: Int, r: Int, color: Int) {
            for (j in -r..r) { val half = sqrt((r + .4f) * (r + .4f) - j * j).toInt(); box(x - half, y + j, half * 2 + 1, 1, color) }
        }
        /** سطر لكل صف، و# يعني بيكسل. */
        fun art(x: Int, y: Int, color: Int, vararg rows: String) =
            rows.forEachIndexed { j, r -> r.forEachIndexed { i, ch -> if (ch == '#') box(x + i, y + j, 1, 1, color) } }
        fun twinkle(x: Int, y: Int, f: Int, shift: Int, color: Int) {
            when ((f + shift) % 16) {
                0, 5 -> box(x, y, 1, 1, color)
                1, 4 -> art(x - 1, y - 1, color, ".#.", "###", ".#.")
                2, 3 -> art(x - 2, y - 2, color, "..#..", "..#..", "##.##", "..#..", "..#..")
            }
        }
    }

    private fun bob(f: Int, period: Int = 24) = (sin(f * 2 * PI / period) * 1.4).roundToInt()

    private fun Pen.scene(n: Int, f: Int) {
        when (n) {
            0 -> { // كتاب صفحاته بتتقلب وكاب بيطير
                box(2, 19, 28, 12, blue); box(3, 18, 12, 11, white); box(17, 18, 12, 11, white); box(15, 19, 2, 11, ink)
                for (k in 0..3) { box(5, 20 + k * 2, 8 - k % 2 * 2, 1, grey); box(19, 20 + k * 2, 8 - (k + 1) % 2 * 2, 1, grey) }
                val flip = f % 24
                if (flip < 10) { val w = abs(10 - flip * 2); box(if (flip < 5) 17 else 15 - w, 16 - (5 - abs(5 - flip)) / 2, w + 1, 12, sky) }
                val y = 2 + bob(f)
                art(6, y, lilac, ".........##.........", "......########......", "...##############...", "####################",
                    "...##############...", "......########......")
                box(11, y + 6, 10, 3, c("7C5CFF"))
                val swing = bob(f, 16)
                box(23, y + 4, 1, 4, gold); box(23 + swing, y + 8, 1, 2, gold); box(22 + swing, y + 10, 3, 2, amber)
                twinkle(3, 11, f, 0, gold); twinkle(28, 3, f, 7, white); twinkle(29, 14, f, 11, mint)
            }
            1 -> { // سهم يخبط في الهدف، وبعدين علامة صح
                val hit = f - 12
                val grow = if (hit in 0..3) 1 else 0
                disc(13, 18, 12 + grow, pink); disc(13, 18, 9 + grow, white); disc(13, 18, 6, red); disc(13, 18, 3, white); disc(13, 18, 1, gold)
                val d = if (f < 12) 12 - f else 0
                if (f < 44) {
                    for (k in 0..11) box(13 + k + d, 18 - k - d, 2, 1, ink)
                    art(23 + d, 3 - d, mint, "#..#.", "##.##", ".####", "..###", "...##")
                }
                if (hit in 0..7) for (k in 0 until 8) {
                    val a = k * PI / 4; val r = 3 + hit * 2
                    box(13 + (cos(a) * r).toInt(), 18 + (sin(a) * r).toInt(), 2, 2, if (k % 2 == 0) gold else white)
                }
                if (f in 24..43) { disc(25, 26, 6, green); art(21, 23, white, "........#", ".......##", "#.....##.", "##...##..", ".##.##...", "..###....", "...#.....") }
                twinkle(3, 4, f, 3, white)
            }
            2 -> { // JIN: يفكر وبعدين تنور الفكرة
                val y = 10 + bob(f)
                box(10, y - 4, 1, 4, grey); box(9, y - 6, 3, 3, if (f % 12 < 6) pink else gold)
                box(3, y, 18, 15, mint); box(4, y - 1, 16, 17, mint); box(5, y + 2, 14, 10, ink)
                box(1, y + 5, 2, 5, green); box(21, y + 5, 2, 5, green)
                val blink = f % 24 in 20..21
                box(7, y + 4, 3, if (blink) 1 else 3, sky); box(14, y + 4, 3, if (blink) 1 else 3, sky)
                box(10, y + 9, 4, if (f >= 24 && f % 4 < 2) 2 else 1, white)
                box(7, y + 17, 10, 6, green); art(9, y + 18, gold, "###.#.#..#", ".#..#.##.#", ".#..#.#.##", "##..#.#..#")
                box(19, 1, 13, 10, white); box(20, 11, 3, 1, white); box(20, 12, 1, 1, white)
                if (f < 24) for (k in 0..2) box(21 + k * 4, 5 - if ((f / 3) % 3 == k) 1 else 0, 2, 2, blue)
                else { art(23, 2, amber, ".###.", "#####", "#####", ".###.", ".###."); box(24, 7, 3, 2, ink) }
                if (f >= 24) { twinkle(29, 16, f, 0, gold); twinkle(3, 3, f, 5, gold) }
            }
            3 -> { // أعمدة بتطلع درجة درجة ونجمة
                box(2, 29, 28, 1, white); box(2, 6, 1, 23, white)
                val colors = intArrayOf(sky, lilac, pink, gold)
                for (k in 0..3) {
                    val full = 6 + k * 4; val h = ((f - k * 5) * 2).coerceIn(1, full)
                    box(5 + k * 6, 29 - h, 5, h, colors[k]); box(5 + k * 6, 29 - h, 5, 1, white)
                }
                if (f >= 30) {
                    val y = 1 + bob(f, 12)
                    art(19, y, gold, ".....#.....", "....###....", "###########", ".#########.", "..#######..", "..###.###..", ".##.....##.")
                    twinkle(16, 4, f, 0, white); twinkle(30, 11, f, 8, white)
                }
                for (k in 0 until min(f / 2, 14)) box(5 + k, 17 - k * 2 / 3, 2, 1, mint)
            }
            4 -> { // موبايل بينزّل التحديث
                box(8, 1, 16, 30, white); box(7, 2, 18, 28, white); box(9, 4, 14, 23, ink); box(14, 28, 4, 1, grey)
                if (f < 32) {
                    val y = 7 + (f % 8) / 2
                    box(14, y, 4, 7, sky); art(11, y + 7, sky, "##########", ".########.", "..######..", "...####...", "....##....")
                } else { disc(16, 14, 6, green); art(12, 11, white, "........#", ".......##", "#.....##.", "##...##..", ".##.##...", "..###....", "...#.....") }
                box(11, 23, 10, 2, blue); box(11, 23, (f * 10 / 32).coerceAtMost(10), 2, mint)
                twinkle(3, 8, f, 0, gold); twinkle(28, 6, f, 6, pink); twinkle(28, 24, f, 11, sky); twinkle(3, 25, f, 3, mint)
            }
            else -> { // ونش بيبني الحيطة طوبة طوبة
                box(2, 2, 2, 29, gold); box(2, 2, 27, 2, gold); for (k in 0..6) box(2, 6 + k * 4, 2, 1, amber)
                val step = f / 8; val part = f % 8
                for (k in 0 until step) box(8 + k % 3 * 8, 27 - k / 3 * 4, 7, 3, if (k % 2 == 0) pink else red)
                if (step < 6) {
                    val tx = 8 + step % 3 * 8; val ty = 27 - step / 3 * 4
                    val y = 7 + (ty - 7) * min(part, 6) / 6
                    box(tx + 3, 4, 1, y - 4, white); box(tx, y, 7, 3, sky)
                } else { twinkle(12, 14, f, 0, white); twinkle(24, 12, f, 5, mint); twinkle(18, 18, f, 10, gold) }
                box(1, 31, 30, 1, grey)
            }
        }
    }

    private fun frames(n: Int) = scenes.getOrPut(n) {
        val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val pen = Pen(Canvas(bmp)); val pixels = IntArray(1024)
        List(48) { f ->
            bmp.eraseColor(0); pen.scene(n, f); bmp.getPixels(pixels, 0, 32, 0, 0, 32, 32)
            (0 until 1024).filter { pixels[it] ushr 24 > 0 }.map { Cell(it % 32, it / 32, pixels[it]) }
        }.also { bmp.recycle() }
    }

    fun draw(canvas: Canvas, n: Int, time: Long, step: Float, cx: Float, cy: Float, k: Float, since: Float, shown: Float, finger: PointF?) {
        if (shown <= 0f) return
        if (n != lastScene) { // البيكسلات بتسيب مكانها وتتلم في الرسمة الجديدة
            fromCount = shownCount; px.copyInto(fromX); py.copyInto(fromY); lastScene = n
        }
        val moving = android.animation.ValueAnimator.areAnimatorsEnabled()
        val cells = frames(n)[if (moving) ((time / 83) % 48).toInt() else 40]
        val size = k * 100 / 32
        shake *= .9f.pow(step)
        cells.forEachIndexed { i, cell ->
            var x = cx + (cell.x - 16) * size; var y = cy + (cell.y - 16) * size
            val t = ((since - (i % 13) * .02f) / .7f).coerceIn(0f, 1f)
            val e = 1 - (1 - t).pow(3)
            if (e < 1f) {
                val sx = if (fromCount > 0) fromX[i % fromCount] else cx + (Random.nextFloat() - .5f) * 30 * size
                val sy = if (fromCount > 0) fromY[i % fromCount] else cy + 20 * size
                x = sx + (x - sx) * e; y = sy + (y - sy) * e
            }
            if (shake > .02f) { x += (Random.nextFloat() - .5f) * shake * size * 2; y += (Random.nextFloat() - .5f) * shake * size * 2 }
            finger?.let {
                val dx = x - it.x; val dy = y - it.y; val d = max(sqrt(dx * dx + dy * dy), 1f)
                if (d < 60) { x += dx / d * (60 - d) * .4f; y += dy / d * (60 - d) * .4f }
            }
            px[i] = x; py[i] = y
            paint.color = (cell.color and 0xFFFFFF) or ((shown * 255).toInt() shl 24)
            val half = size * .46f
            canvas.drawRect(x - half, y - half, x + half, y + half, paint)
        }
        shownCount = cells.size
    }
}
