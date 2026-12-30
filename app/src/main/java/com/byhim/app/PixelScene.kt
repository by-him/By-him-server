package com.byhim.app

import android.content.res.Resources
import android.graphics.*
import kotlin.math.*

private const val S = 64

/** مشاهد المقدمة: فريمات بيكسل جاهزة بتتقدّم لوحدها، وبتتفك وتتجمع بين الصفحات. */
class PixelScene(private val res: Resources) {
    private val sheets = HashMap<Int, Bitmap>()
    private val bounds = HashMap<Int, Rect>()
    private val grid = IntArray(S * S)
    private val ox = FloatArray(S * S); private val oy = FloatArray(S * S)
    private val vx = FloatArray(S * S); private val vy = FloatArray(S * S)
    private val paint = Paint().apply { isAntiAlias = false }
    private var page = -1
    private var left = 0f; private var top = 0f; private var cell = 0f
    private var born = 0L; private var changed = -10000L
    private var lookUntil = 0L; private var side = 1; private var wind = 0f; private var waveUntil = 0L; private var touching = false
    private val dst = RectF(); private val bgPaint = Paint().apply { isFilterBitmap = false }
    private var jumpAt = -10000L
    private val skies = HashMap<Int, Bitmap>(); private var starAt = -10000L
    private var clouds: Bitmap? = null
    private val dawn = HashMap<Int, Bitmap>()

    /** مشهد لكل صفحة، واللمسة ليها رد فعل حوالين الشخصية. */
    private fun pageSky(canvas: Canvas, n: Int, time: Long, w: Float, ground: Float, shown: Float, seconds: Float) {
        fun strip() = skies.getOrPut(0) { BitmapFactory.decodeResource(res, R.drawable.sky_0, BitmapFactory.Options().apply { inScaled = false }) }
        val since = time - starAt
        val f = if (since < 1200) 8 + (since / 150).toInt() else (time / 300 % 8).toInt()
        val px = scenePx(w, ground)
        val left0 = snap(w / 2 - 90 * px)
        dst.set(left0, ground - 262 * px, left0 + 180 * px, ground + 58 * px)
        fun put(i: Int, frame: Int, alpha: Float) {
            bgPaint.alpha = (alpha * 255).toInt()
            canvas.drawBitmap(strip(), Rect(frame * 180, 0, frame * 180 + 180, 320), dst, bgPaint)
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
        // الشط: JIN ماشي، الموجة تجيب إزازة، ولما ترجع تكشف النسخة مكتوبة على الرمل
        fun beach(alpha: Float) {
            val bmp = dawn.getOrPut(R.drawable.beach) { BitmapFactory.decodeResource(res, R.drawable.beach, BitmapFactory.Options().apply { inScaled = false }) }
            val raw = if (android.animation.ValueAnimator.areAnimatorsEnabled()) ((time - beachAt) * 9 / 1000).toInt() else 119
            val fr = if (raw < 120) raw.coerceAtLeast(0) else 96 + (raw - 96) % 24
            bgPaint.alpha = (alpha * 255).toInt()
            canvas.drawBitmap(bmp, Rect(fr * 180, 0, fr * 180 + 180, 320), dst, bgPaint)
            if (raw >= 48) sandText(canvas, fr, px, alpha)
        }
        // لسه بنبني: الشخصية و JIN مع بعض، و"قريبًا" كبيرة بنفس بيكسل المشهد
        fun coming(alpha: Float) {
            val bmp = dawn.getOrPut(R.drawable.coming) { BitmapFactory.decodeResource(res, R.drawable.coming, BitmapFactory.Options().apply { inScaled = false }) }
            val fr = if (android.animation.ValueAnimator.areAnimatorsEnabled()) (time / 140 % 16).toInt() else 0
            bgPaint.alpha = (alpha * 255).toInt()
            canvas.drawBitmap(bmp, Rect(fr * 180, 0, fr * 180 + 180, 320), dst, bgPaint)
            canvas.drawBitmap(soon, null, RectF(dst.left, dst.top + 96 * px, dst.right, dst.top + 176 * px), bgPaint)
        }
        fun show(i: Int, frame: Int, alpha: Float) = when (i) { 0 -> put(i, frame, alpha); 1 -> meadow(alpha); 2 -> school(alpha); 3 -> lake(alpha); 4 -> beach(alpha); else -> coming(alpha) }
        show(n, f, shown)
        if (n == 0) { // غيوم بتعدي ورا الشباك قدّام القمر
            val bmp = clouds ?: BitmapFactory.decodeResource(res, R.drawable.clouds_0, BitmapFactory.Options().apply { inScaled = false }).also { clouds = it }
            val c = (time / 450 % 64).toInt()
            val l = w / 2 - 48 * px; val u = ground - 218 * px
            bgPaint.alpha = (shown * 255).toInt()
            canvas.drawBitmap(bmp, Rect(c * 96, 0, c * 96 + 96, 188), RectF(l, u, l + 96 * px, u + 188 * px), bgPaint)
        }
    }

    private val soon: Bitmap by lazy {
        Bitmap.createBitmap(180, 80, Bitmap.Config.ARGB_8888).also { b ->
            val p = Paint().apply {
                isAntiAlias = false; textAlign = Paint.Align.CENTER; textSize = 52f
                typeface = res.getFont(R.font.readex); fontVariationSettings = "'wght' 700"
            }
            val c = Canvas(b)
            p.color = 0xFF2A1B3D.toInt(); c.drawText("قريبًا", 92f, 58f, p)
            p.color = 0xFFFFE6B0.toInt(); c.drawText("قريبًا", 90f, 55f, p)
        }
    }

    private class Lamp(val x: Float, val y: Float, val color: Int, val power: Float, val reach: Float)
    private val lamps = arrayOf(
        arrayOf(Lamp(30f, 101f, 0xFFD696, .55f, 90f), Lamp(150f, 101f, 0xFFD696, .55f, 90f)),
        arrayOf(Lamp(140f, 70f, 0xFFE8B4, .85f, 200f)),
        arrayOf(Lamp(145f, 165f, 0xFFC4A0, .8f, 110f)),
        arrayOf(Lamp(90f, 75f, 0xE6E0D0, .7f, 180f)))
    private val litColor = IntArray(S * S)

    private fun solid(x: Int, y: Int) = x in 0 until S && y in 0 until S && grid[y * S + x] ushr 24 == 255

    /** النور بينعكس على الشخصية: لمعة على الحرف المواجه للمصدر وظل خفيف على الناحية التانية. */
    private fun reflect(n: Int, px: Float, sceneLeft: Float) {
        val k = cell / px
        for (i in grid.indices) {
            val c = grid[i]; litColor[i] = c
            if (c ushr 24 != 255) continue
            val gx = i % S; val gy = i / S
            val sx = (left + gx * cell - sceneLeft) / px; val sy = 262f - (63 - gy) * k
            var r = Color.red(c).toFloat(); var g = Color.green(c).toFloat(); var b = Color.blue(c).toFloat()
            for (l in lamps[n]) {
                val dx = l.x - sx; val dy = l.y - sy
                val d = hypot(dx, dy).coerceAtLeast(1f)
                val fall = l.power / (1 + (d / l.reach).pow(2))
                val ox = if (abs(dx / d) > .38f) sign(dx).toInt() else 0
                val oy = if (abs(dy / d) > .38f) sign(dy).toInt() else 0
                // بيكسلين لقدّام علشان الإطار الغامق ما ياكلش اللمعة
                val near = !solid(gx + ox, gy + oy) || !solid(gx + 2 * ox, gy + 2 * oy)
                val far = !near && (!solid(gx - ox, gy - oy) || !solid(gx - 2 * ox, gy - 2 * oy))
                val a = fall * (if (near) .5f else .12f)
                r += (Color.red(l.color) - r) * a; g += (Color.green(l.color) - g) * a; b += (Color.blue(l.color) - b) * a
                if (far) { val dim = 1 - .25f * fall; r *= dim; g *= dim; b *= dim }
            }
            litColor[i] = Color.rgb(r.toInt(), g.toInt(), b.toInt())
        }
    }

    /** رقم النسخة المتثبتة، بيتكتب على الرمل. */
    var version = ""
    private var beachAt = 0L
    private val density = res.displayMetrics.density
    private fun snap(v: Float) = round(v * density) / density
    /** بيكسل المشهد = عدد صحيح من بيكسلات الشاشة، علشان المربعات تطلع متساوية. */
    private fun scenePx(w: Float, ground: Float) = ceil(max(w / 180f, ground / 262f) * density - .02f) / density

    private val glyphs = mapOf(
        'B' to "11110 10001 10001 11110 10001 10001 11110", 'Y' to "10001 10001 01010 00100 00100 00100 00100",
        'H' to "10001 10001 10001 11111 10001 10001 10001", 'I' to "11111 00100 00100 00100 00100 00100 11111",
        'M' to "10001 11011 10101 10101 10001 10001 10001", 'V' to "10001 10001 10001 10001 01010 01010 00100",
        '.' to "00000 00000 00000 00000 00000 01100 01100", '0' to "01110 10001 10011 10101 11001 10001 01110",
        '1' to "00100 01100 00100 00100 00100 00100 01110", '2' to "01110 10001 00001 00010 00100 01000 11111",
        '3' to "11110 00001 00001 01110 00001 00001 11110", '4' to "00010 00110 01010 10010 11111 00010 00010",
        '5' to "11111 10000 11110 00001 00001 10001 01110", '6' to "00110 01000 10000 11110 10001 10001 01110",
        '7' to "11111 00001 00010 00100 01000 01000 01000", '8' to "01110 10001 10001 01110 10001 10001 01110",
        '9' to "01110 10001 10001 01111 00001 00010 01100").mapValues { it.value.replace(" ", "") }

    /** نفس حركة الموجة اللي في الرسمة: الكتابة بتظهر من ورا المية وهي راجعة. */
    private fun waveFront(f: Int): Float {
        val idle = 208f + 3f * sin(f * PI.toFloat() / 12)
        if (f !in 48..68) return idle
        val t = (f - 48) / 20f
        return 260f + (idle - 260f) * (t * t * (3 - 2 * t))
    }

    private fun sandText(canvas: Canvas, f: Int, px: Float, alpha: Float) {
        val number = version.takeWhile { it.isDigit() || it == '.' }
        canvas.save()
        canvas.clipRect(dst.left, dst.top + (waveFront(f) + 3) * px, dst.right, dst.bottom)
        fun line(text: String, y: Int) {
            // الرقم الطويل بيصغّر علشان يفضل جنب JIN
            val unit = if (text.length * 12 <= 90) 2 else 1
            val start = 116 - (text.length * 6 - 1) * unit / 2
            for (pass in 0..1) {
                paint.color = if (pass == 0) 0xFFF0D29C.toInt() else 0xFF5A3A1E.toInt()
                paint.alpha = (alpha * 255).toInt()
                val drop = if (pass == 0) 1 else 0
                text.forEachIndexed { k, ch ->
                    glyphs[ch]?.forEachIndexed { j, bit ->
                        if (bit == '1') {
                            val x = dst.left + (start + (k * 6 + j % 5) * unit) * px
                            val v = dst.top + (y + j / 5 * unit + drop) * px
                            canvas.drawRect(x, v, x + unit * px, v + unit * px, paint)
                        }
                    }
                }
            }
        }
        line("BY HIM", 226)
        if (number.isNotEmpty()) line("V$number", 244)
        canvas.restore()
    }

    /** بيتنده لما التليفون المفروض يهتز. */
    var onBuzz: (() -> Unit)? = null
    private var lastFrame = -1

    fun scatter(force: Float) { jumpAt = android.os.SystemClock.uptimeMillis() }

    private fun sheet(n: Int) = sheets.getOrPut(n) {
        val id = intArrayOf(R.drawable.intro_0, R.drawable.intro_1, R.drawable.intro_2,
            R.drawable.intro_3)[n.coerceIn(0, 3)]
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

    /** خط الأرض بالـ dp، علشان التدرج اللي تحت يبدأ منه. */
    var floorY = 0f
        private set
    private var lastSeconds = 60f
    private var from: IntArray? = null; private var to: IntArray? = null
    private var cols = 0; private var rows = 0; private var block = 1f

    /** صورة الصفحة كلها مربعات: كل مربع بيكسل واحد. */
    private fun snapshot(n: Int, time: Long, w: Float, seconds: Float): IntArray {
        val bmp = Bitmap.createBitmap(cols, rows, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.scale(1 / block, 1 / block)
        pageSky(c, n.coerceIn(0, 5), time, w, floorY, 1f, seconds)
        if (n < 4) for (i in grid.indices) {
            val color = litColor[i]
            if (color ushr 24 == 0) continue
            paint.color = color
            val x = left + (i % S) * cell; val y = top + (i / S) * cell
            c.drawRect(x, y, x + cell, y + cell, paint)
        }
        return IntArray(cols * rows).also { bmp.getPixels(it, 0, cols, 0, 0, cols, rows); bmp.recycle() }
    }

    /** البيكسلات تتناثر من الصفحة القديمة وتتلمّ تكوّن الجديدة. */
    private fun scatterPixels(canvas: Canvas, a: IntArray, b: IntArray, t: Float, shown: Float) {
        for (i in a.indices) {
            val h1 = (i * 37 % 101) / 101f; val h2 = (i * 53 % 97) / 97f; val h3 = (i * 29 % 89) / 89f
            val e = ease((t - h1 * .3f) / .7f)
            val c = if (e < .5f) a[i] else b[i]
            if (c ushr 24 == 0) continue
            val wave = sin(e * PI.toFloat())
            val reach = wave * block * (6 + h3 * 22)
            val x = (i % cols) * block + cos(h2 * 6.28f) * reach
            val y = (i / cols) * block + sin(h2 * 6.28f) * reach
            val size = block * (1 - .45f * wave)
            paint.color = c; paint.alpha = (shown * (c ushr 24)).toInt()
            canvas.drawRect(x, y, x + size, y + size, paint)
        }
    }

    fun draw(canvas: Canvas, n: Int, color: Int, time: Long, step: Float, cx: Float, cy: Float, width: Float, height: Float,
             since: Float, shown: Float, finger: PointF?) {
        if (shown <= 0f) return
        val moving = android.animation.ValueAnimator.areAnimatorsEnabled()
        if (born == 0L) born = time
        if (n != page) {
            lastFrame = -1
            from = null; to = null
            // الصورة القديمة بتتاخد قبل ما المقاسات تتغير
            if (page >= 0 && moving && cols > 0) { from = snapshot(page, time, cx * 2, lastSeconds); changed = time }
            starAt = -10000L
            if (n == 4) beachAt = time + if (from != null) TRANSITION else 0L
            page = n
        }
        wind += ((if (finger != null) (finger.x - cx) / width * 2f else 0f) - wind) * .08f
        val r = boundsOf(n.coerceAtMost(3))
        // أكبر مقاس، والأرض ثابتة فوق النصوص بمسافة
        cell = min((width + 16) / r.width(), height / (S - r.top + 2))
        val floor = snap(cy + height / 2 - cell)
        // بيكسل الشخصية = ٢ بيكسل من المشهد بالظبط (أو ١ لو المساحة ضيقة)
        val unit = scenePx(cx * 2, floor)
        cell = if ((64 - r.top + 2) * unit * 2 <= height) unit * 2 else unit
        left = snap(cx - cell * r.exactCenterX())
        top = floor - 63 * cell
        floorY = top + 63 * cell
        lastSeconds = if (moving) since else 60f
        val px = scenePx(cx * 2, floorY)
        val t = (time - changed) / TRANSITION.toFloat()
        val changing = from != null && t < 1f
        // الصفحة الجديدة بتظهر في آخر الانتقال علشان مفيش قفزة
        val real = if (changing) shown * ((t - .8f) / .2f).coerceIn(0f, 1f) else shown
        if (!changing) {
            from = null; to = null
            block = 3 * px
            cols = ceil(cx * 2 / block).toInt(); rows = ceil((floorY + 58 * px) / block).toInt()
            pageSky(canvas, n.coerceIn(0, 5), time, cx * 2, floorY, shown, lastSeconds)
        }
        if (n >= 4) grid.fill(0) // الشط مرسوم كامل، مفيش شخصية فوقيه
        if (touching && finger == null) starAt = time
        if (touching && finger == null) waveUntil = time + 1400
        touching = finger != null
        if (finger != null) {
            lookUntil = time + 100
            // يبص على اتجاه الصباع: شمال، يمين، فوق، تحت
            val dx = finger.x - cx; val dy = finger.y - cy
            side = if (abs(dx) > abs(dy)) (if (dx < 0) 1 else 2) else (if (dy < 0) 3 else 4)
        }
        if (n < 4) {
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
        reflect(n, px, snap(cx - 90 * px))
        }
        if (changing) {
            val old = from!!
            canvas.drawColor(0xFF0E0A18.toInt())
            val next = to ?: snapshot(n, time, cx * 2, 0f).also { to = it }
            scatterPixels(canvas, old, next, t, shown)
            if (real <= 0f) return
            pageSky(canvas, n.coerceIn(0, 5), time, cx * 2, floorY, real, lastSeconds)
        }
        if (n >= 4) return

        val enter = if (moving) ease((time - born) / 900f) else 1f
        val hop = (time - jumpAt) / 500f
        val float = if (!moving) 0f else 0f -
            (if (hop in 0f..1f) sin(hop * PI.toFloat()) * cell * 3 else 0f) - (1 - enter) * cell * 26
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
            var c = litColor[i]
            if (c ushr 24 == 0) continue
            rx += ox[i]; ry += oy[i]
            paint.color = c; paint.alpha = (real * (c ushr 24)).toInt()
            canvas.drawRect(rx, ry, rx + cell, ry + cell, paint)
        }
    }

    /** مدة حركة الصفحة بالثواني: كل الفريمات مرة واحدة (٩ في الثانية). */
    fun duration(n: Int) = sheet(n.coerceIn(0, 3)).width / S / 9f

    companion object { const val TRANSITION = 1200L }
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
