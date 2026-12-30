package com.byhim.app

import android.content.res.Resources
import android.graphics.*
import kotlin.math.*

private const val S = 64

/** مشاهد المقدمة: فريمات بيكسل جاهزة بتتقدّم لوحدها، وبتتفك وتتجمع بين الصفحات. */
class PixelScene(private val res: Resources) {
    private val sheets = HashMap<Int, Bitmap>()
    private val bounds = HashMap<Int, Rect>()
    private val grid = IntArray(S * S); private val old = IntArray(S * S)
    private val oldX = FloatArray(S * S); private val oldY = FloatArray(S * S)
    private val ox = FloatArray(S * S); private val oy = FloatArray(S * S)
    private val vx = FloatArray(S * S); private val vy = FloatArray(S * S)
    private val paint = Paint()
    private var page = -1; private var oldCount = 0; private var oldCell = 0f
    private var left = 0f; private var top = 0f; private var cell = 0f
    private var born = 0L; private var changed = -10000L
    private var lookUntil = 0L; private var side = 1; private var wind = 0f; private var waveUntil = 0L; private var touching = false
    private var oldPage = -1
    private val backs = HashMap<Int, Bitmap>(); private val dst = RectF(); private val bgPaint = Paint().apply { isFilterBitmap = false }
    private var jumpAt = -10000L
    private val skies = HashMap<Int, Bitmap>(); private var starAt = -10000L; private var turnAt = -10000L
    private var skyPage = -1; private var prevSky = -1
    private var clouds: Bitmap? = null
    private val dawn = HashMap<Int, Bitmap>()

    /** مشهد لكل صفحة، واللمسة ليها رد فعل حوالين الشخصية. */
    private fun pageSky(canvas: Canvas, n: Int, time: Long, w: Float, ground: Float, shown: Float, seconds: Float) {
        val ids = intArrayOf(R.drawable.sky_0, R.drawable.sky_1, R.drawable.sky_2, R.drawable.sky_3, R.drawable.sky_4, R.drawable.sky_5)
        fun strip(i: Int) = skies.getOrPut(i) { BitmapFactory.decodeResource(res, ids[i], BitmapFactory.Options().apply { inScaled = false }) }
        if (n != skyPage) { prevSky = skyPage; skyPage = n; turnAt = time; starAt = -10000L }
        val since = time - starAt
        val f = if (since < 1200) 8 + (since / 150).toInt() else (time / 300 % 8).toInt()
        val px = max(w / 180f, ground / 262f)
        dst.set(w / 2 - 90 * px, ground - 262 * px, w / 2 + 90 * px, ground + 58 * px)
        val t = ((time - turnAt) / 700f).coerceIn(0f, 1f)
        fun put(i: Int, frame: Int, alpha: Float) {
            bgPaint.alpha = (alpha * 255).toInt()
            canvas.drawBitmap(strip(i), Rect(frame * 180, 0, frame * 180 + 180, 320), dst, bgPaint)
        }
        // صفحة المرج: سما ثابتة، غيوم ماشية، وشجر وزرع بيتهزوا مع الهوا
        fun meadow(alpha: Float) {
            fun layer(id: Int) = dawn.getOrPut(id) { BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false }) }
            bgPaint.alpha = (alpha * 255).toInt()
            canvas.drawBitmap(layer(R.drawable.meadow_sky), null, dst, bgPaint)
            val move = (time % 216_000) / 600f
            canvas.save(); canvas.clipRect(dst)
            for (k in 0..1) {
                val l = dst.left + (k * 360 - move) * px
                canvas.drawBitmap(layer(R.drawable.meadow_clouds), null, RectF(l, dst.top, l + 360 * px, dst.bottom), bgPaint)
            }
            canvas.restore()
            val g = (time / 320 % 8).toInt()
            canvas.drawBitmap(layer(R.drawable.meadow_tree), Rect(g * 180, 0, g * 180 + 180, 320), dst, bgPaint)
        }
        // مدرسة يابانية وساكورا، والورق بيقع
        fun school(alpha: Float) {
            fun layer(id: Int) = dawn.getOrPut(id) { BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false }) }
            bgPaint.alpha = (alpha * 255).toInt()
            canvas.drawBitmap(layer(R.drawable.school), null, dst, bgPaint)
            val g = (time / 220 % 8).toInt()
            canvas.drawBitmap(layer(R.drawable.petals), Rect(g * 180, 0, g * 180 + 180, 320), dst, bgPaint)
            if ((seconds * 9f).toInt() in 100..127) {
                val u = dst.width() / 180f
                canvas.drawBitmap(layer(R.drawable.bubble), null,
                    RectF(dst.left + 28 * u, dst.top + 108 * u, dst.left + 160 * u, dst.top + 152 * u), bgPaint)
            }
        }
        // القمر ينزل يمين، الشمس تطلع من الشمال وتلف، والقمر يرجع
        fun lake(alpha: Float) {
            fun layer(id: Int) = dawn.getOrPut(id) { BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false }) }
            val fr = seconds * 9f
            val k = (time / 330 % 8).toInt()
            val src = Rect(k * 180, 0, k * 180 + 180, 320)
            fun lin(a: Int, b: Int) = ((fr - a) / (b - a)).coerceIn(0f, 1f)
            val day = min(lin(87, 104), 1f - lin(125, 140))
            fun both(night: Int, light: Int) {
                bgPaint.alpha = (alpha * 255).toInt()
                canvas.drawBitmap(layer(night), src, dst, bgPaint)
                bgPaint.alpha = (alpha * day * 255).toInt()
                canvas.drawBitmap(layer(light), src, dst, bgPaint)
                bgPaint.alpha = (alpha * 255).toInt()
            }
            val u = dst.width() / 180f
            fun orb(id: Int, t: Float) {
                val dx = 125 * sin(t * 1.5f) * u
                val dy = 190 * (1 - cos(t * 1.5f)) * u
                canvas.drawBitmap(layer(id), null, RectF(dst.left + dx, dst.top + dy, dst.right + dx, dst.bottom + dy), bgPaint)
            }
            canvas.save(); canvas.clipRect(dst)
            both(R.drawable.lake_night_sky, R.drawable.lake_day_sky)
            orb(R.drawable.lake_moon, if (fr < 115) lin(75, 95) else lin(130, 150) - 1)
            orb(R.drawable.lake_sun, -1 + lin(84, 104) + lin(118, 140))
            if (fr >= 45 && fr < 75) canvas.drawBitmap(layer(R.drawable.score_30), null, dst, bgPaint)
            if (fr >= 152) canvas.drawBitmap(layer(R.drawable.score_100), null, dst, bgPaint)
            both(R.drawable.lake_night_land, R.drawable.lake_day_land)
            canvas.restore()
        }
        fun show(i: Int, frame: Int, alpha: Float) = when (i) { 1 -> meadow(alpha); 2 -> school(alpha); 3 -> lake(alpha); else -> put(i, frame, alpha) }
        if (t < 1f && prevSky >= 0) { show(prevSky, 0, shown); show(n, f, shown * t) } else show(n, f, shown)
        if (n == 0) { // غيوم بتعدي ورا الشباك قدّام القمر
            val bmp = clouds ?: BitmapFactory.decodeResource(res, R.drawable.clouds_0, BitmapFactory.Options().apply { inScaled = false }).also { clouds = it }
            val c = (time / 450 % 64).toInt()
            val l = w / 2 - 48 * px; val u = ground - 218 * px
            bgPaint.alpha = (shown * (if (prevSky >= 0) t else 1f) * 255).toInt()
            canvas.drawBitmap(bmp, Rect(c * 96, 0, c * 96 + 96, 188), RectF(l, u, l + 96 * px, u + 188 * px), bgPaint)
        }
    }

    /** بيتنده لما التليفون المفروض يهتز. */
    var onBuzz: (() -> Unit)? = null
    private var lastFrame = -1

    private val glowPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) }
    private val shadePaint = Paint()

    private fun radial(canvas: Canvas, p: Paint, x: Float, y: Float, r: Float, inner: Int, outer: Int) {
        p.shader = RadialGradient(x, y, r, inner, outer, Shader.TileMode.CLAMP)
        canvas.drawPaint(p)
    }

    /** إضاءة ناعمة خارجة من مصدرها: توهج قريب وهالة واسعة بتدوب بالتدريج. */
    private fun soft(c: Canvas, p: Paint, x: Float, y: Float, rx: Float, ry: Float, color: Int, v: Float) {
        val stops = FloatArray(12) { it / 11f }
        val tail = exp(-4f)
        val colors = IntArray(12) { val t = stops[it]; val k = (exp(-4f * t * t) - tail) / (1 - tail)
            (color and 0xFFFFFF) or ((v * k * 255).toInt() shl 24) }
        p.shader = RadialGradient(0f, 0f, 1f, colors, stops, Shader.TileMode.CLAMP)
        p.isDither = true
        c.save(); c.translate(x, y); c.scale(rx, ry); c.drawCircle(0f, 0f, 1f, p); c.restore()
    }

    private fun light(canvas: Canvas, n: Int, time: Long, w: Float, ground: Float, shown: Float) {
        if (n > 2) return // صفحة البحر منوّرة من رسمتها
        val px = max(w / 180f, ground / 262f)
        fun glow(x: Float, y: Float, rx: Float, ry: Float, color: Int, v: Float) =
            soft(canvas, glowPaint, w / 2 + (x - 90) * px, ground + (y - 262) * px, rx * px, ry * px, color, v * shown)
        shadePaint.shader = RadialGradient(w / 2, ground - 110 * px, 250 * px,
            intArrayOf(0, 0, ((if (n == 0) .5f else if (n == 1) .22f else .08f) * shown * 255).toInt() shl 24 or 0x140A18),
            floatArrayOf(0f, .3f, 1f), Shader.TileMode.CLAMP)
        canvas.drawPaint(shadePaint)
        if (n == 0) for (x in floatArrayOf(30f, 150f)) {
            glow(x, 101f, 22f, 22f, 0xFFD9A0, .6f)
            glow(x, 110f, 90f, 100f, 0xFFB866, .26f)
            glow(x, 262f, 60f, 16f, 0xFFB866, .22f)
        } else if (n == 2) {
            glow(145f, 165f, 30f, 30f, 0xFFF0CC, .6f)
            glow(145f, 165f, 130f, 110f, 0xFFB880, .3f)
        } else {
            glow(140f, 70f, 36f, 36f, 0xFFF0C0, .75f)
            glow(140f, 70f, 170f, 170f, 0xFFD890, .3f)
            glow(100f, 262f, 110f, 22f, 0xFFD890, .16f)
        }
    }

    fun scatter(force: Float) { jumpAt = android.os.SystemClock.uptimeMillis() }

    private fun sheet(n: Int) = sheets.getOrPut(n) {
        val id = intArrayOf(R.drawable.intro_0, R.drawable.intro_1, R.drawable.intro_2,
            R.drawable.intro_3, R.drawable.intro_4, R.drawable.intro_5)[n.coerceIn(0, 5)]
        BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false })
    }

    private fun boundsOf(n: Int) = bounds.getOrPut(n) {
        val r = Rect()
        for (f in 0 until sheet(n).width / S) {
            sheet(n).getPixels(grid, 0, S, f * S, 0, S, S)
            for (i in grid.indices) if (grid[i] ushr 24 != 0) r.union(i % S, i / S, i % S + 1, i / S + 1)
        }
        r
    }

    /** يتقدّم ٥ ثواني، يقف ٣، ويرجع بالعكس. */
    private fun progress(seconds: Float): Float {
        val s = max(0f, seconds) % 11f
        return when { s < 6.4f -> s / 6.4f; s < 8.5f -> 1f; else -> (11f - s) / 2.5f }
    }

    /** المكتبة: القصة بتتعرض مرة واحدة لقدّام، وبعدها لوب القراءة. */
    private fun libraryFrame(seconds: Float, count: Int): Int {
        val f = (max(0f, seconds) * 9f).toInt()
        val loop = 18
        return if (f < count) f else count - loop + (f - count) % loop
    }

    private fun ease(v: Float) = v.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    private fun keep() {
        oldCount = 0
        for (i in grid.indices) if (grid[i] ushr 24 != 0) {
            old[oldCount] = grid[i]
            oldX[oldCount] = left + (i % S) * cell + ox[i]; oldY[oldCount] = top + (i / S) * cell + oy[i]
            oldCount++
        }
        oldCell = cell
    }

    private val airX = FloatArray(40); private val airY = FloatArray(40)
    private val airVX = FloatArray(40); private val airVY = FloatArray(40)

    /** تلج، ورق ورد، سحاب، فراشات ليل، وورق شجر: بتتحرك مع اتجاه الصباع وتهرب منه. */
    private fun weather(canvas: Canvas, n: Int, time: Long, step: Float, w: Float, h: Float, shown: Float,
                        finger: PointF?, moving: Boolean) {
        val clock = if (moving) (time % 600_000) / 1000f else 0f
        val dt = step.coerceAtMost(2f)
        for (k in 0 until 34) {
            val seed = k * .61803f % 1f
            val fall = when (n) { 0 -> -6f - seed * 8; 1 -> 18f + seed * 20; 3 -> 20f + seed * 18; 4 -> -20f - seed * 26; else -> 2f + seed * 4 }
            val drift = when (n) { 1 -> 12f; 3 -> 16f; else -> 0f }
            var x = (seed * 7.31f * w + clock * drift + sin(clock + k) * 9) % w
            var y = (k * 53f % h + clock * fall) % h
            if (y < 0f) y += h
            x += airX[k]; y += airY[k]
            if (finger != null) {
                val dx = x - finger.x; val dy = y - finger.y
                val d = hypot(dx, dy)
                if (d < 80f && d > .1f) { val f = (1 - d / 80f) * 1.8f * dt; airVX[k] += dx / d * f; airVY[k] += dy / d * f }
            }
            airVX[k] = (airVX[k] + wind * .35f * dt - airX[k] * .012f * dt) * .9f
            airVY[k] = (airVY[k] - airY[k] * .012f * dt) * .9f
            airX[k] += airVX[k] * dt; airY[k] += airVY[k] * dt
            paint.color = when (n) {
                0 -> 0xFFFFE2A8.toInt()
                1 -> if (k % 2 == 0) 0xFFFFB7CE.toInt() else 0xFFFF8FB3.toInt()
                2 -> if (k % 4 == 0) 0xFFFFE27A.toInt() else Color.WHITE
                3 -> if (k % 2 == 0) 0xFFFFB067.toInt() else 0xFFE8663D.toInt()
                else -> 0xFFE4FBFF.toInt()
            }
            val glow = if (n == 0 || n == 2) .25f + .65f * abs(sin(clock * 2 + k)) else .85f
            paint.alpha = (shown * glow * 255).toInt()
            if (n == 1 || n == 3) {
                val flip = if (sin(clock * 4 + k) > 0) 6f else 0f
                canvas.drawRect(x, y, x + 6, y + 4, paint)
                canvas.drawRect(x + flip - 2, y + 4, x + flip + 3, y + 7, paint)
            } else {
                val size = if (n == 4) 4f + k % 3 * 2 else 3f + k % 2
                canvas.drawRect(x, y, x + size, y + size, paint)
            }
        }
    }

    /** الأرض والمنظر بنفس حجم بيكسل الشخصية، علشان يبقوا مشهد واحد. */
    private fun scenery(canvas: Canvas, n: Int, time: Long, cx: Float, shown: Float) {
        val ids = intArrayOf(R.drawable.bg_0, R.drawable.bg_1, R.drawable.bg_2, R.drawable.bg_3, R.drawable.bg_4)
        fun put(k: Int, a: Float) {
            val bmp = backs.getOrPut(k) { BitmapFactory.decodeResource(res, ids[k], BitmapFactory.Options().apply { inScaled = false }) }
            val y = top + 63 * cell - 150 * cell
            dst.set(cx - 36 * cell, y, cx + 36 * cell, y + 200 * cell)
            bgPaint.alpha = (a * 255).toInt()
            canvas.drawBitmap(bmp, null, dst, bgPaint)
        }
        val t = ((time - changed) / 700f).coerceIn(0f, 1f)
        if (t < 1f && oldPage >= 0) put(oldPage.coerceAtMost(4), shown)
        put(n, shown * t)
    }

    fun draw(canvas: Canvas, n: Int, color: Int, time: Long, step: Float, cx: Float, cy: Float, width: Float, height: Float,
             since: Float, shown: Float, finger: PointF?) {
        if (shown <= 0f) return
        val moving = android.animation.ValueAnimator.areAnimatorsEnabled()
        if (born == 0L) born = time
        if (n != page) {
            lastFrame = -1
            if (page >= 0) { keep(); changed = time; oldPage = page }
            page = n
        }
        wind += ((if (finger != null) (finger.x - cx) / width * 2f else 0f) - wind) * .08f
        val r = boundsOf(n)
        // أكبر مقاس، والأرض ثابتة فوق النصوص بمسافة
        cell = min((width + 16) / r.width(), height / (S - r.top + 2))
        val floor = cy + height / 2 - cell
        if (n <= 3) cell *= .72f
        left = cx - cell * r.exactCenterX()
        top = floor - 63 * cell
        pageSky(canvas, n.coerceIn(0, 5), time, cx * 2, top + 63 * cell, shown,
            if (android.animation.ValueAnimator.areAnimatorsEnabled()) since else 60f)
        if (touching && finger == null) starAt = time
        if (touching && finger == null) waveUntil = time + 1400
        touching = finger != null
        if (finger != null) {
            lookUntil = time + 100
            // يبص على اتجاه الصباع: شمال، يمين، فوق، تحت
            val dx = finger.x - cx; val dy = finger.y - cy
            side = if (abs(dx) > abs(dy)) (if (dx < 0) 1 else 2) else (if (dy < 0) 3 else 4)
        }
        val count = sheet(n).width / S
        val frame = when {
            !moving -> count - 1
            n <= 3 -> libraryFrame(since, count)
            else -> (progress(since) * (count - 1)).roundToInt()
        }
        if (moving && n <= 2 && frame != lastFrame) {
            val cues = when (n) { 0 -> intArrayOf(50, 60); 1 -> intArrayOf(24, 69); else -> intArrayOf(128, 144) }
            if (cues.any { lastFrame < it && frame >= it && lastFrame >= 0 }) onBuzz?.invoke()
        }
        lastFrame = frame
        val row = when {
            time < lookUntil -> side
            time < waveUntil -> 5 + (time / 180 % 2).toInt()
            else -> 0
        }
        sheet(n).getPixels(grid, 0, S, frame * S, row * S, S, S)

        val enter = if (moving) ease((time - born) / 900f) else 1f
        val hop = (time - jumpAt) / 500f
        val float = if (!moving) 0f else 0f -
            (if (hop in 0f..1f) sin(hop * PI.toFloat()) * cell * 3 else 0f) - (1 - enter) * cell * 26
        val t = if (moving) (time - changed) / 950f else 1f
        val morph = t < 1f && oldCount > 0
        val total = if (morph) grid.count { it ushr 24 != 0 } else 0
        var k = 0
        val dt = step.coerceAtMost(2f)
        val radius = cell * 7
        for (i in grid.indices) {
            var rx = left + (i % S) * cell; var ry = top + (i / S) * cell + float
            if (finger != null) {
                val dx = rx + ox[i] - finger.x; val dy = ry + oy[i] - finger.y
                val d = hypot(dx, dy)
                if (d < radius && d > .1f) { val f = (1 - d / radius) * 2f * dt; vx[i] += dx / d * f; vy[i] += dy / d * f }
            }
            vx[i] = (vx[i] - ox[i] * .14f * dt) * .76f; vy[i] = (vy[i] - oy[i] * .14f * dt) * .76f
            ox[i] += vx[i] * dt; oy[i] += vy[i] * dt
            var c = grid[i]
            if (c ushr 24 == 0) continue
            rx += ox[i]; ry += oy[i]
            var size = cell
            if (morph) {
                val from = (k.toLong() * oldCount / total).toInt()
                val h1 = (k * 37 % 101) / 101f; val h2 = (k * 53 % 97) / 97f
                val e = ease((t - h1 * .3f) / .7f)
                val burst = sin(e * PI.toFloat()) * cell * 8
                rx = oldX[from] + (rx - oldX[from]) * e + cos(h2 * 6.28f) * burst
                ry = oldY[from] + (ry - oldY[from]) * e + sin(h2 * 6.28f) * burst
                size = (oldCell + (cell - oldCell) * e) * (1 - .3f * sin(e * PI.toFloat()))
                if (e < .5f) c = old[from]
                k++
            }
            paint.color = c; paint.alpha = (shown * (c ushr 24)).toInt()
            val seam = if (!morph && c ushr 24 == 255 && shown >= 1f) 1f else 0f // يقفل الخطوط الرفيعة بين البيكسلات
            canvas.drawRect(rx, ry, rx + size + seam, ry + size + seam, paint)
        }
        light(canvas, n, time, cx * 2, top + 63 * cell, shown)
    }
}

/** خلفية كل صفحة حسب لونها: تلج، ورد وقت الغروب، صبح، ليل، ورق أخضر. */
object PixelBack {
    fun make(res: Resources, w: Float, h: Float, color: Int): Bitmap {
        val hue = FloatArray(3).also { Color.colorToHSV(color, it) }[0]
        val id = when {
            hue > 290f -> R.drawable.bg_1
            hue < 22f -> R.drawable.bg_3
            hue < 70f -> R.drawable.bg_0
            hue < 215f -> R.drawable.bg_4
            else -> R.drawable.bg_2
        }
        return BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false })
    }
}
