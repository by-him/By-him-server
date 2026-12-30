package com.byhim.app

import android.graphics.*
import kotlin.math.*

private const val W = 64
private const val H = 72
private const val SKIN = 0xFFFDD3AE.toInt()
private const val HAIR = 0xFF20302D.toInt()

/** رسوم المقدمة بالبيكسل: شخصية بتتفاعل، ولون التيشرت بيمشي مع لون الصفحة. */
class PixelScene {
    private val grid = IntArray(W * H)
    private val ox = FloatArray(W * H); private val oy = FloatArray(W * H)
    private val vx = FloatArray(W * H); private val vy = FloatArray(W * H)
    private val paint = Paint()
    private var shake = 0f
    private var lookX = 0; private var lookY = 0; private var lookUntil = 0L
    private var main = 0; private var dark = 0; private var deep = 0; private var light = 0; private var pale = 0

    fun scatter(force: Float) { shake = force / 12f }

    private fun tones(color: Int) {
        val hsv = FloatArray(3).also { Color.colorToHSV(color, it) }
        fun t(s: Float, v: Float) = Color.HSVToColor(floatArrayOf(hsv[0], s.coerceIn(0f, 1f), v))
        main = color; dark = t(hsv[1], hsv[2] * .65f); deep = t(hsv[1], .25f)
        light = t(.45f, .95f); pale = t(.16f, 1f)
    }

    private fun px(x: Int, y: Int, c: Int) { if (x in 0 until W && y in 0 until H) grid[y * W + x] = c }
    private fun box(x: Int, y: Int, w: Int, h: Int, c: Int) { for (j in y until y + h) for (i in x until x + w) px(i, j, c) }
    /** مستطيل بأركان مقصوصة */
    private fun soft(x: Int, y: Int, w: Int, h: Int, c: Int) { box(x + 1, y, w - 2, h, c); box(x, y + 1, w, h - 2, c) }
    private fun line(x0: Int, y0: Int, x1: Int, y1: Int, c: Int, t: Int = 2) {
        val n = max(1, max(abs(x1 - x0), abs(y1 - y0)))
        for (k in 0..n) box(x0 + (x1 - x0) * k / n, y0 + (y1 - y0) * k / n, t, t, c)
    }
    private fun stamp(x: Int, y: Int, c: Int, vararg rows: String) =
        rows.forEachIndexed { j, r -> r.forEachIndexed { i, ch -> if (ch == '#') px(x + i, y + j, c) } }
    private fun check(x: Int, y: Int, c: Int) { line(x, y + 2, x + 2, y + 4, c, 1); line(x + 2, y + 4, x + 6, y, c, 1) }
    private fun cross(x: Int, y: Int, c: Int) { line(x, y, x + 4, y + 4, c, 1); line(x + 4, y, x, y + 4, c, 1) }
    private fun ease(v: Float) = v.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    private fun part(p: Float, a: Float, b: Float) = ease((p - a) / (b - a))
    private fun mixi(a: Int, b: Int, k: Float) = (a + (b - a) * k).roundToInt()

    /** رايح جاي: وقفة، يتقدّم، وقفة، ويرجع بالعكس. */
    private fun progress(seconds: Float): Float {
        val s = seconds.coerceAtLeast(0f) % 11f
        return if (s < 5f) ((s - .4f) / 4f).coerceIn(0f, 1f) else ((10.6f - s) / 4f).coerceIn(0f, 1f)
    }

    /** الشخصية: [x] نص الراس و[y] أعلى الشعر. */
    private fun person(x: Int, y: Int, clock: Float, confused: Boolean, happy: Boolean) {
        val bob = if (sin(clock * 2.4f) > .4f) 1 else 0
        val hx = x + if (confused) lookX else 0
        val hy = y + bob
        // الجسم
        soft(x - 8, y + 16, 16, 15, main); box(x - 1, y + 18, 2, 10, pale)
        box(x - 2, y + 14, 4, 3, SKIN)
        // الراس والشعر
        soft(hx - 7, hy, 14, 15, SKIN)
        soft(hx - 7, hy, 14, 5, HAIR); box(hx - 7, hy + 4, 2, 6, HAIR); box(hx + 2, hy + 4, 5, 2, HAIR)
        val blink = !confused && clock % 3.2f > 3.05f
        val ex = if (confused) lookX else 0
        val ey = if (confused) lookY else 0
        for (side in intArrayOf(-4, 2)) box(hx + side + ex, hy + 8 + ey, 2, if (confused) 2 else 1, if (blink) dark else HAIR)
        when {
            confused -> { box(hx - 1, hy + 11, 2, 2, HAIR); box(hx - 5, hy + 6, 3, 1, HAIR); box(hx + 2, hy + 5, 3, 1, HAIR) }
            happy -> { box(hx - 2, hy + 12, 4, 1, HAIR); px(hx - 3, hy + 11, HAIR); px(hx + 2, hy + 11, HAIR) }
            else -> box(hx - 1, hy + 12, 3, 1, HAIR)
        }
        if (confused) {
            val qy = hy - 11 - if (sin(clock * 8) > 0) 1 else 0
            val qx = if (hx > W / 2) hx - 13 else hx + 8
            soft(qx - 1, qy - 1, 9, 11, Color.WHITE)
            stamp(qx + 1, qy, dark, ".###.", "#...#", "....#", "...#.", "..#..", "..#..", ".....", "..#..")
        }
    }

    private fun arm(x0: Int, y0: Int, x1: Int, y1: Int) { line(x0, y0, x1, y1, SKIN, 3) }

    private fun scene(n: Int, p: Float, clock: Float, q: Boolean) {
        grid.fill(0)
        // جو الليل: نجوم بتلمع وقمر
        for (k in 0 until 22) {
            val x = (k * 29 + 7) % W; val y = (k * 17 + 3) % 40
            val tw = sin(clock * 2 + k * 1.7f)
            if (tw > -.3f) px(x, y, pale)
            if (tw > .85f && k % 3 == 0) { px(x - 1, y, light); px(x + 1, y, light); px(x, y - 1, light); px(x, y + 1, light) }
        }
        if (n != 0 && n != 2) stamp(3, 2, pale, "..###.", ".##...", "##....", "##....", "##....", ".##...", "..###.")
        box(2, 68, 60, 2, dark)
        for (k in 0 until 12) box(4 + k * 5, 70, 2, 1, deep)
        val tap = if (sin(clock * 11) > 0) 1 else 0
        when (n) {
            0 -> { // لابتوب وقبعة التخرج
                person(32, 24, clock, q, p > .5f)
                soft(14, 45, 36, 21, deep); box(16, 47, 32, 17, dark)
                if (p < .25f) stamp(29, 51, pale, "#...", "##..", "###.", "####", "###.", "##..", "#...")
                else for (k in 0..3) box(19, 49 + k * 4, (26 * part(p, .25f + k * .12f, .5f + k * .12f)).toInt() - k * 2, 2, if (k == 0) pale else light)
                box(10, 66, 44, 2, pale)
                arm(16, 62 - tap, 19, 64 - tap); arm(45, 62 - (1 - tap), 42, 64 - (1 - tap))
                val cy = mixi(2, 20, part(p, .65f, 1f))
                box(21, cy + 2, 22, 2, main); box(26, cy, 12, 2, light); box(27, cy + 4, 10, 2, dark)
                box(42, cy + 3, 1, 7 + tap, Color.WHITE)
            }
            1 -> { // ورقة الامتحان: يلاقي الغلطة ويصلحها
                soft(29, 13, 32, 52, Color.WHITE); soft(39, 9, 12, 7, light)
                for (k in 0..3) {
                    val y = 21 + k * 11
                    box(42, y, 15, 2, dark); box(42, y + 4, 10, 1, light)
                    if (p > .08f + k * .13f) if (k == 2 && p < .78f) cross(33, y, deep) else check(32, y, main)
                }
                val row = if (p > .65f) 2 else (p * 5).toInt().coerceIn(0, 3)
                person(13, 30, clock, q, p > .8f)
                arm(19, 50, 27, 23 + row * 11)
            }
            2 -> { // JIN: سؤال وشرح
                val fy = 8 + (sin(clock * 2) * 1.5f).roundToInt()
                box(47, fy, 2, 5, pale); box(46, fy - 2, 4, 3, if (tap == 0) Color.WHITE else light)
                soft(38, fy + 5, 20, 16, pale); soft(40, fy + 8, 16, 11, deep)
                val eye = if (q) lookX else 0
                box(43 + eye, fy + 11, 3, 2, light); box(50 + eye, fy + 11, 3, 2, light)
                box(44, fy + 16, if (p > .4f && tap == 0) 8 else 7, 1, light)
                soft(41, fy + 23, 14, 14, main); box(46, fy + 27, 4, 4, Color.WHITE)
                line(38, fy + 25, 35, fy + 31, pale); line(56, fy + 25, 59, fy + 31, pale)
                person(14, 38, clock, q, p > .85f)
                if (p in .08f..0.4f) { soft(21, 24, 11, 11, Color.WHITE); stamp(24, 25, dark, ".###.", "#...#", "...#.", "..#..", ".....", "..#..") }
                if (p in .4f..0.55f) for (k in 0..2) box(27 + k * 4, 24 - if ((clock * 6).toInt() % 3 == k) 1 else 0, 2, 2, pale)
                if (p > .55f) {
                    soft(5, 7, 30, 20, Color.WHITE)
                    for (k in 0..2) box(8, 11 + k * 5, (23 * part(p, .55f + k * .1f, .7f + k * .1f)).toInt(), 2, dark)
                    if (p > .92f) check(27, 20, main)
                }
            }
            3 -> { // منصة وكأس وأعمدة المستوى
                for (k in 0..2) {
                    val h = (4 + (k + 1) * 6 * part(p, k * .15f, .5f + k * .15f)).toInt()
                    box(2 + k * 5, 68 - h, 4, h, if (k == 1) light else dark)
                }
                box(20, 54, 24, 14, pale); box(44, 60, 16, 8, light)
                stamp(30, 56, dark, ".##.", "###.", ".##.", ".##.", ".##.", ".##.", "####")
                val up = mixi(12, 0, part(p, .2f, .8f))
                person(32, 23, clock, q, true)
                arm(25, 42, 17, 30 + up); arm(38, 42, 47, 30 + up)
                soft(43, 19 + up, 12, 8, Color.WHITE); box(47, 27 + up, 4, 3, light); box(45, 30 + up, 8, 2, Color.WHITE)
                box(48, 21 + up, 2, 3, main)
                if (p > .75f) for (k in 0 until 18) px((k * 23 + 5) % W, ((clock * 14 + k * 11) % 50).toInt(), if (k % 2 == 0) pale else main)
            }
            4 -> { // موبايل وتحديث
                soft(34, 18, 24, 46, deep); box(36, 21, 20, 37, dark); box(43, 60, 6, 1, pale)
                val ay = mixi(42, 25, (clock * .7f) % 1f)
                stamp(41, ay, Color.WHITE, "....##....", "...####...", "..######..", ".########.", "##########")
                box(44, ay + 5, 4, 10, Color.WHITE)
                box(39, 53, 14, 2, deep); box(39, 53, (14 * p).toInt(), 2, light)
                if (p > .45f) { val by = 8 + tap; soft(53, by, 9, 11, Color.WHITE); box(56, by + 2, 3, 5, main); box(56, by + 8, 3, 2, main) }
                person(16, 30, clock, q, p > .5f)
                arm(22, 50, 33, mixi(56, 46, p))
            }
            else -> { // في البناء
                box(50, 0, 1, mixi(6, 24, p), pale)
                soft(42, mixi(6, 24, p), 18, 8, Color.WHITE)
                for (k in 0..2) {
                    val y = mixi(-8, 60 - k * 8, part(p, k * .25f, .4f + k * .25f))
                    soft(42, y, 18, 7, if (k == 1) light else pale)
                }
                person(20, 34, clock, q, p > .6f)
                soft(13, 29 + if (sin(clock * 2.4f) > .4f) 1 else 0, 14, 6, Color.WHITE); box(11, 35, 18, 2, light)
                val swing = if (tap == 0) 0 else 4
                arm(27, 52, 36, 44 + swing); box(35, 40 + swing, 6, 3, dark)
            }
        }
    }

    fun draw(canvas: Canvas, n: Int, color: Int, time: Long, step: Float, cx: Float, cy: Float, width: Float, height: Float,
             since: Float, shown: Float, finger: PointF?) {
        if (shown <= 0f) return
        val moving = android.animation.ValueAnimator.areAnimatorsEnabled()
        val clock = if (moving) (time % 600_000) / 1000f else 0f
        val cell = min(width / W, height / H)
        val left = cx - cell * W / 2; val top = cy - cell * H / 2
        if (finger != null) {
            // يبص ناحية الصباع
            lookX = ((finger.x - cx) / (cell * 10)).roundToInt().coerceIn(-1, 1)
            lookY = ((finger.y - cy) / (cell * 14)).roundToInt().coerceIn(-1, 1)
            lookUntil = time + 1400
        }
        tones(color)
        scene(n, if (moving) progress(since) else 1f, clock, time < lookUntil)
        val dt = step.coerceAtMost(2f)
        val radius = cell * 9
        for (y in 0 until H) for (x in 0 until W) {
            val i = y * W + x
            val rx = left + x * cell; val ry = top + y * cell
            if (finger != null) {
                val dx = rx + ox[i] - finger.x; val dy = ry + oy[i] - finger.y
                val d = hypot(dx, dy)
                if (d < radius && d > .1f) { val f = (1 - d / radius) * 3.2f * dt; vx[i] += dx / d * f; vy[i] += dy / d * f }
            }
            if (shake > .05f && grid[i] != 0) { vx[i] += sin(i * 12.9f) * shake * 4; vy[i] += cos(i * 7.7f) * shake * 4 }
            vx[i] = (vx[i] - ox[i] * .09f * dt) * .82f; vy[i] = (vy[i] - oy[i] * .09f * dt) * .82f
            ox[i] += vx[i] * dt; oy[i] += vy[i] * dt
            val c = grid[i]
            if (c == 0) continue
            paint.color = c; paint.alpha = (shown * 255).toInt()
            canvas.drawRect(rx + ox[i], ry + oy[i], rx + ox[i] + cell + .25f, ry + oy[i] + cell + .25f, paint)
        }
        shake = 0f
    }
}
