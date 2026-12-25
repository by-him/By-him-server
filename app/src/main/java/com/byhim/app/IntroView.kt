
package com.byhim.app

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import kotlin.math.*
import kotlin.random.Random

private class Page(val a: String, val b: String, val desc: String, val color: Int, val tint: Int, val g: List<Int>)
private fun hex(s: String) = s.split(' ').map { Color.parseColor("#$it") }

private val pages = listOf(
    Page("كل مذاكرتك", "في مكانها", "محاضراتك وامتحاناتك ومتابعة مستواك كلها قدامك، من غير ما تدوّر بين الجروبات واللينكات.",
        0xFF1A73FF.toInt(), 0xFFBCD4FF.toInt(), hex("e4ecff 3f86ff 2457e6 5b93ff 2b63dc 10266b")),
    Page("اعرف", "غلطك فين", "حل الامتحان وشوف نتيجتك على طول، وراجع كل سؤال وقعت فيه قبل ما يتكرر.",
        0xFFFF4A2E.toInt(), 0xFFFFE0A8.toInt(), hex("ffc86e ffa22e ff3b28 ffa53a ff5a2a 8a1f17")),
    Page("واقف في حتة؟", "اسأل JIN", "ابعتله سؤالك في أي وقت، وهو يشرحهولك خطوة خطوة لحد ما يثبت معاك.",
        0xFF8B4DFF.toInt(), 0xFFE2C6FF.toInt(), hex("f0d9ff b366ff 7c2ff0 b075ff 7c3aed 2e1270")),
    Page("تابع", "مستواك", "كل مادة قدامك بنسبة تقدمها، فتعرف أنت فين وتبدأ منين وتكمّل إيه.",
        0xFF10A878.toInt(), 0xFFB6FFE0.toInt(), hex("d2fff0 34e0a1 0c9a70 3fe0aa 10a878 064d45")))

private class Dot {
    var x = Random.nextFloat() * 400
    var y = Random.nextFloat() * 500
    var vx = 0f
    var vy = 0f
    val r = Random.nextFloat() * 1.1f + .6f
    val f = Random.nextFloat() * 6.3f
}

class IntroView(context: Context) : View(context) {
    private var done = false
    private var ripX = 0f
    private var ripY = 0f
    private var ripAt = 0L
    private var grow = 1f
    private val d = resources.displayMetrics.density
    private val face = resources.getFont(R.font.readex)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face }
    private val dots = List(2000) { Dot() }
    private var targets = emptyList<PointF>()
    private var w = 0f
    private var h = 0f
    private var i = 0
    private var old = 0
    private val born = SystemClock.uptimeMillis()
    private var changed = born
    private var last = born
    private var progress = 0f
    private var downX = 0f
    private var downY = 0f
    private var downAt = 0L
    private var held = false
    private var finger: PointF? = null

    private fun ease(t: Float) = 1 - (1 - t.coerceIn(0f, 1f)).pow(3)
    private fun alpha(c: Int, a: Float) = (c and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)
    private fun mix(c: Int, a: Float) = Color.rgb(
        (Color.red(c) * a + 255 * (1 - a)).toInt(),
        (Color.green(c) * a + 255 * (1 - a)).toInt(),
        (Color.blue(c) * a + 255 * (1 - a)).toInt()
    )

    private fun font(p: Paint, size: Float, weight: Int) {
        p.textSize = size
        p.fontVariationSettings = "'wght' $weight"
    }

    override fun onSizeChanged(nw: Int, nh: Int, ow: Int, oh: Int) {
        w = nw / d
        h = nh / d
        form()
    }

    private fun go(n: Int) {
        val next = n.coerceIn(0, pages.size - 1)
        if (next == i) return
        old = i
        i = next
        progress = 0f
        grow = 0f
        changed = SystemClock.uptimeMillis()
        form()
        dots.forEach {
            it.vx += (Random.nextFloat() - .5f) * 14
            it.vy += (Random.nextFloat() - .5f) * 14
        }
    }

    private fun form() {
        val bw = w.toInt()
        val bh = (h * .6f).toInt()
        if (bw <= 0 || bh <= 0) return
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val k = min(bw * .74f, bh * .62f) / 100
        c.translate(bw / 2f, bh * .5f)
        c.scale(k, k)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val line = Paint(fill).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val clear = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        fun path(vararg p: Float) = Path().apply {
            moveTo(p[0], p[1])
            for (j in 2 until p.size step 2) lineTo(p[j], p[j + 1])
        }
        fun stroke(width: Float, vararg p: Float) {
            line.strokeWidth = width
            c.drawPath(path(*p), line)
        }
        fun poly(vararg p: Float) = c.drawPath(path(*p).apply { close() }, fill)
        fun cut(on: Boolean) {
            fill.xfermode = if (on) clear else null
            line.xfermode = fill.xfermode
        }
        fun spark(x: Float, y: Float, r: Float) = c.drawPath(Path().apply {
            moveTo(x, y - r)
            quadTo(x, y, x + r, y)
            quadTo(x, y, x, y + r)
            quadTo(x, y, x - r, y)
            quadTo(x, y, x, y - r)
        }, fill)

        when (if (done) 4 else i) {
            0 -> {
                c.drawPath(Path().apply {
                    moveTo(-30f, 0f)
                    lineTo(0f, 13f)
                    lineTo(30f, 0f)
                    lineTo(30f, 24f)
                    quadTo(0f, 46f, -30f, 24f)
                    close()
                }, fill)
                cut(true)
                stroke(7f, -52f, -12f, 0f, 11f, 52f, -12f)
                cut(false)
                poly(0f, -36f, 52f, -13f, 0f, 10f, -52f, -13f)
                stroke(4.5f, 43f, -13f, 43f, 20f)
                poly(39f, 18f, 47f, 18f, 50f, 36f, 36f, 36f)
            }
            1 -> {
                line.strokeWidth = 9f
                c.drawCircle(-4f, 4f, 41f, line)
                c.drawCircle(-4f, 4f, 23f, line)
                c.drawCircle(-4f, 4f, 8f, fill)
                cut(true)
                stroke(18f, -4f, 4f, 46f, -46f)
                cut(false)
                stroke(6f, -4f, 4f, 42f, -42f)
                poly(-6f, 6f, 0f, -12f, 12f, 0f)
                stroke(5f, 35f, -49f, 34f, -34f, 49f, -35f)
                stroke(5f, 43f, -55f, 42f, -42f, 55f, -43f)
            }
            2 -> {
                val t = Paint(fill).apply {
                    typeface = face
                    textAlign = Paint.Align.CENTER
             }
            }
             3 -> {
                font(t, 54f, 700)
                c.drawText("ASSHOLE", 0f, 21f, t)
                spark(36f, -38f, 17f)
                spark(19f, -49f, 7f)
                spark(-37f, 38f, 11f)
            }
            4 -> {
                line.strokeWidth = 15f
                c.drawCircle(0f, 0f, 24f, line)
                for (j in 0 until 8) {
                    val a = j * PI.toFloat() / 4
                    stroke(13f, cos(a) * 31, sin(a) * 31, cos(a) * 42, sin(a) * 42)
                }
            }
            else -> {
                c.drawPath(Path().apply {
                    moveTo(-27f, -42f)
                    lineTo(27f, -42f)
                    lineTo(25f, -20f)
                    quadTo(21f, 8f, 0f, 12f)
                    quadTo(-21f, 8f, -25f, -20f)
                    close()
                }, fill)
                line.strokeWidth = 6.5f
                for (q in listOf(1f, -1f)) {
                    c.drawPath(Path().apply {
                        moveTo(q * 26, -35f)
                        cubicTo(q * 52, -38f, q * 46, -4f, q * 19, 0f)
                    }, line)
                }
                c.drawRect(-6f, 9f, 6f, 29f, fill)
                poly(-17f, 28f, 17f, 28f, 23f, 44f, -23f, 44f)
                cut(true)
                c.drawPath(Path().apply {
                    for (j in 0 until 10) {
                        val a = j * PI.toFloat() / 5 - PI.toFloat() / 2
                        val r = if (j % 2 == 1) 6f else 14f
                        if (j == 0) moveTo(cos(a) * r, -20 + sin(a) * r)
                        else lineTo(cos(a) * r, -20 + sin(a) * r)
                    }
                    close()
                }, fill)
                cut(false)
            }
        }

        val pts = ArrayList<PointF>()
        for (y in 0 until bh step 3) {
            for (x in 0 until bw step 3) {
                if (Color.alpha(bmp.getPixel(x, y)) > 128) {
                    pts.add(PointF(x.toFloat(), y.toFloat()))
                }
            }
        }
        pts.shuffle()
        targets = pts
        bmp.recycle()
    }

    private fun oval(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, color: Int, stop: Float, a: Float) {
        paint.shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(alpha(color, a), alpha(color, a), alpha(color, 0f)),
            floatArrayOf(0f, stop, 1f),
            Shader.TileMode.CLAMP
        ).apply {
            setLocalMatrix(Matrix().apply {
                setScale(w * rx, h * ry)
                postTranslate(w * x, h * y)
            })
        }
        c.drawRect(0f, 0f, w, h, paint)
    }

    private fun background(c: Canvas, g: List<Int>, a: Float) {
        paint.alpha = (a * 255).toInt()
        paint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(g[3], g[4], g[5], Color.BLACK),
            floatArrayOf(0f, .25f, .5f, .74f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w, h, paint)
        paint.alpha = 255
        oval(c, .5f, .26f, .9f, .27f, g[2], .3f, a)
        oval(c, .05f, .03f, .75f, .30f, g[1], 0f, a)
        oval(c, .95f, .10f, .70f, .28f, g[0], 0f, a)
    }

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = (now - last).coerceAtMost(50)
        last = now
        val age = (now - born) / 1000f
        val ready = age > 2.3f
        val page = pages[i]
        val bottom = (rootWindowInsets?.systemWindowInsetBottom ?: 0) / d
        c.drawColor(Color.BLACK)
        c.save()
        c.scale(d, d)

        val light = ease((age - 2.3f) / 2.4f)
        val cross = ((now - changed) / 500f).coerceIn(0f, 1f)
        if (cross < 1) background(c, pages[old].g, light)
        background(c, page.g, light * cross)
        paint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(0, 0x80000000.toInt(), Color.BLACK),
            floatArrayOf(.45f, .62f, .8f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        if (ready) {
            val rad = min(w * .74f, h * .6f * .62f) * .8f
            paint.shader = RadialGradient(w / 2, h * .3f, rad, 0x33000000, 0, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h * .6f, paint)
            paint.shader = null
        }

        if (ready && targets.isNotEmpty()) {
            for ((k, p) in dots.withIndex()) {
                val q = targets[k % targets.size]
                p.vx += (q.x + sin(now % 100000 / 700f + p.f) * 1.3f - p.x) * .014f
                p.vy += (q.y + cos(now % 100000 / 800f + p.f) * 1.3f - p.y) * .014f
                finger?.let {
                    val dx = p.x - it.x
                    val dy = p.y - it.y
                    val s = dx * dx + dy * dy
                    if (s < 4900) {
                        val f = (4900 - s) / 4900 * 3 / max(sqrt(s), 1f)
                        p.vx += dx * f
                        p.vy += dy * f
                    }
                }
                p.vx *= .85f
                p.vy *= .85f
                p.x += p.vx
                p.y += p.vy
                paint.color = alpha(
                    if (k % 3 == 0) page.tint else Color.WHITE,
                    .7f + .3f * sin(now % 100000 / 500f + p.f * 3)
                )
                c.drawCircle(p.x, p.y, p.r, paint)
            }
        }

        val skipY = h - bottom - 36
        val barY = skipY - 58
        val descTop = barY - 94
        val titleY = descTop - 12
        val brandY = titleY - 40
        val right = w - 42
        val shown = if (now - born < 4000) (age - 3.2f) / .65f else (now - changed) / 400f

        font(text, 42f, 600)
        text.letterSpacing = .24f
        text.textAlign = Paint.Align.LEFT
        text.shader = null

        val logo = "BY HIM"
        var logoWidth = 0f
        logo.forEach { ch ->
            logoWidth += text.measureText(ch.toString())
        }

        val move = ((age - 2.3f) / 1.25f)
            .coerceIn(0f, 1f)
            .let { it * it * (3f - 2f * it) }

        val scale = 1f - move * 2f / 3f
        val startX = (w - logoWidth) / 2f
        val metrics = text.fontMetrics
        val centerY = h / 2f - (metrics.ascent + metrics.descent) / 2f

        val x = startX +
            (right + 3f - logoWidth / 3f - startX) * move

        val y = centerY + (brandY - centerY) * move

        var cursor = 0f

        c.save()
        c.translate(x, y)
        c.scale(scale, scale)

        logo.forEachIndexed { k, ch ->
            val t = ease((age - .25f - k * .07f) / 1.2f)
            text.color = alpha(Color.WHITE, t)
            text.maskFilter = if (t < .98f)
                BlurMaskFilter(14f * (1f - t) + .1f, BlurMaskFilter.Blur.NORMAL)
            else null

            c.drawText(ch.toString(), cursor, (1f - t) * 26f, text)
            cursor += text.measureText(ch.toString())
        }

        text.maskFilter = null

        val sweep = (age - .7f) / 1.7f

        if (sweep > 0f && sweep < 1f) {
            val grown = ease(sweep / .45f)
            val a = if (sweep < .45f)
                .8f * grown
            else
                .8f * (1f - (sweep - .45f) / .55f)

            val half = (logoWidth - 10f) / 2f * grown

            paint.shader = LinearGradient(
                logoWidth / 2f - half - 1f,
                0f,
                logoWidth / 2f + half + 1f,
                0f,
                intArrayOf(0, alpha(Color.WHITE, a), 0),
                null,
                Shader.TileMode.CLAMP
            )

            c.drawRect(
                logoWidth / 2f - half,
                18f,
                logoWidth / 2f + half,
                19f,
                paint
            )

            paint.shader = null
        }

        c.restore()
        text.letterSpacing = 0f

        if (ready) {
            fun bar(top: Float, end: Float, a: Float) {
                if (end <= top) return
                paint.shader = LinearGradient(
                    0f, top, 0f, end,
                    intArrayOf(
                        alpha(page.color, a * .3f),
                        alpha(Color.WHITE, a),
                        alpha(page.color, a * .3f)
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
                paint.setShadowLayer(6f, 0f, 0f, page.color)
                c.drawRoundRect(w - 27, top, w - 24, end, 2f, 2f, paint)
                paint.clearShadowLayer()
                paint.shader = null
            }

            val first = now - born < 5000 && old == i
            val since = if (first) age - 3.2f else (now - changed) / 1000f
            val lineT = ease(since / if (first) .6f else .35f)
            bar(brandY - 14, brandY + 3, move)
            bar(titleY - 26, titleY - 26 + (barY - titleY - 2) * lineT, lineT)

            fun part(k: Int) = ease(
                (since - if (first) .2f + k * .17f else k * .07f) /
                    if (first) .65f else .4f
            )

            val size = (w * .074f).coerceIn(22f, 28f)
            val soft = mix(page.color, .18f)
            val title = if (done) "لسه التطبيق" else page.a
            val hero = if (done) "في البناء" else page.b
            val body = if (done) "بنجهّزلك الشيت الباقي، استنّانا قريب." else page.desc

            text.textAlign = Paint.Align.RIGHT
            var t = part(0)
            font(text, size, 400)
            val wa = text.measureText(title)
            text.shader = LinearGradient(right, 0f, right - wa, 0f, Color.WHITE, soft, Shader.TileMode.CLAMP)
            text.alpha = (t * 255).toInt()
            c.drawText(title, right, titleY + (1 - t) * 12, text)

            t = part(1)
            font(text, size, 700)
            val wb = text.measureText(hero)
            text.shader = LinearGradient(
                right - wa - 8, 0f,
                right - wa - 8 - wb, 0f,
                soft, mix(page.color, .75f),
                Shader.TileMode.CLAMP
            )
            text.alpha = (t * 255).toInt()
            c.drawText(hero, right - wa - 8, titleY + (1 - t) * 12, text)

            t = part(2)
            font(text, 13f, 400)
            text.textAlign = Paint.Align.LEFT
            text.shader = LinearGradient(right, 0f, 24f, 0f, Color.WHITE, mix(page.color, .6f), Shader.TileMode.CLAMP)
            text.alpha = (t * 225).toInt()
            val layout = StaticLayout.Builder.obtain(body, 0, body.length, text, (right - 24).toInt())
                .setTextDirection(TextDirectionHeuristics.RTL)
                .setLineSpacing(0f, 1.3f)
                .build()
            c.save()
            c.translate(24f, descTop + (1 - t) * 12)
            layout.draw(c)
            c.restore()
            text.shader = null

            if (!done) {
                val enter = ease(age - 3.8f)
                grow += (1 - grow) * min(1f, dt / 90f)
                c.save()
                c.translate(0f, (1 - enter) * 22)
                c.saveLayerAlpha(0f, barY - 40, w, barY + 40, (enter * 255).toInt())
                if (held && downY > h - bottom - 130) c.scale(.97f, .97f, w / 2, barY)
                val others = (pages.size - 1) * 17f
                val pill = w - 48 - others
                var edge = w - 24

                for (k in pages.indices) {
                    val on = k == i
                    val pw = if (on) 7 + (pill - 7) * grow else 7f
                    val ph = if (on) 7 + 43 * grow else 7f
                    val r = RectF(edge - pw, barY - ph / 2, edge, barY + ph / 2)
                    paint.color = if (k < i) alpha(Color.WHITE, .22f)
                    else alpha(Color.WHITE, if (on) .08f else .25f)
                    c.drawRoundRect(r, ph / 2, ph / 2, paint)

                    if (on) {
                        c.save()
                        c.clipRect(r.right - pw * progress, r.top, r.right, r.bottom)
                        paint.color = alpha(page.color, .85f)
                        c.drawRoundRect(r, ph / 2, ph / 2, paint)
                        c.restore()

                        font(text, 13f, 600)
                        text.color = Color.WHITE
                        text.textAlign = Paint.Align.CENTER
                        c.drawText(
                            if (i == pages.size - 1) "يلا نبدأ" else "التالي  ←",
                            r.centerX(),
                            barY + 5,
                            text
                        )
                        ripple(c, r, now)
                    }
                    edge -= pw + 10
                }

                c.restore()
                c.restore()

                val late = ease(age - 3.95f)
                font(text, 15f, 600)
                text.color = alpha(Color.WHITE, .55f * late)
                val ty = skipY + 6 + (1 - late) * 22
                text.textAlign = Paint.Align.LEFT
                if (i < pages.size - 1) c.drawText("تخطي", 30f, ty, text)
                text.textAlign = Paint.Align.RIGHT
                if (i > 0) c.drawText("رجوع", w - 30, ty, text)

                if (downY > skipY - 22) {
                    ripple(
                        c,
                        RectF(
                            if (downX < w / 2) 24f else w - 80,
                            skipY - 22,
                            if (downX < w / 2) 80f else w - 24,
                            skipY + 22
                        ),
                        now
                    )
                }
            }

            if (!done && !held && age > 2.3f) {
                progress = min(1f, progress + dt / 6000f)
                if (progress >= 1 && i < pages.size - 1) go(i + 1)
            }
        }

        c.restore()
        postInvalidateOnAnimation()
    }

    private fun ripple(c: Canvas, r: RectF, now: Long) {
        val t = (now - ripAt) / 600f
        if (t >= 1f) return
        c.save()
        c.clipRect(r)
        paint.color = alpha(Color.WHITE, .44f * (1 - t))
        c.drawCircle(ripX, ripY, 10 + 170 * ease(t), paint)
        c.restore()
    }

    private fun buzz() {
        val v = context.getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
        v.vibrate(
            android.os.VibrationEffect.createOneShot(
                12,
                android.os.VibrationEffect.DEFAULT_AMPLITUDE
            )
        )
    }

    private fun setDone(value: Boolean) {
        done = value
        old = i
        progress = 0f
        changed = SystemClock.uptimeMillis()
        form()
        dots.forEach {
            it.vx += (Random.nextFloat() - .5f) * 14
            it.vy += (Random.nextFloat() - .5f) * 14
        }
    }

    fun back(): Boolean {
        if (done) setDone(false)
        else if (i > 0) go(i - 1)
        else return false
        return true
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (SystemClock.uptimeMillis() - born < 2300) return true
        val x = e.x / d
        val y = e.y / d
        val controls = h - (rootWindowInsets?.systemWindowInsetBottom ?: 0) / d - 130

        when (e.action) {
            MotionEvent.ACTION_DOWN -> {
                ripX = x
                ripY = y
                if (y > controls) ripAt = SystemClock.uptimeMillis()
                downX = x
                downY = y
                downAt = e.eventTime
                held = true
                if (y < h * .6f) finger = PointF(x, y)
            }
            MotionEvent.ACTION_MOVE -> {
                if (finger != null) finger = PointF(x, y)
            }
            MotionEvent.ACTION_CANCEL -> {
                held = false
                finger = null
            }
            MotionEvent.ACTION_UP -> {
                held = false
                finger = null
                val dx = x - downX
                val dy = y - downY
                val tap = abs(dx) < 10 && abs(dy) < 10

                if (done) return true

                if (abs(dx) > 40 && abs(dx) > abs(dy)) {
                    go(i + if (dx > 0) 1 else -1)
                } else if (tap && downY > controls) {
                    buzz()
                    if (y > controls + 66) {
                        if (x < w / 2) {
                            if (i < pages.size - 1) setDone(true)
                        } else {
                            go(i - 1)
                        }
                    } else if (i == pages.size - 1) {
                        setDone(true)
                    } else {
                        go(i + 1)
                    }
                } else if (tap && e.eventTime - downAt < 300) {
                    go(i + if (x < w / 2) 1 else -1)
                }
            }
        }
        return true
    }
}
