package com.byhim.app

import android.graphics.*
import kotlin.math.*

/**
 * رسومات المقدمة الست بطابع واحد: أبيض ولمسة بلون الصفحة. [IntroDots] بيحوّلها نقط.
 * كل رسمة طويلة ومتوسّطة، وكل الحركة محسوبة جواه علشان مفيش حاجة تتقص.
 * الحركة رايح جاي (موجة cos) فبترجع بنعومة من غير أي قفزة.
 */
class IntroArt {
    companion object {
        const val LOOP = 6f
        const val HIGH = 120f // مقاس الرسمة 100 عرض × 120 طول
        private const val DEEP = 0xFF120A38.toInt()
    }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val tau = (2 * PI).toFloat()

    /** بيرسم المشهد في مساحة 100×120، و[seconds] جوه لفة طولها [LOOP]. */
    fun draw(c: Canvas, n: Int, color: Int, seconds: Float) {
        val t = swing(seconds, LOOP)
        val bob = swing(seconds, LOOP / 2) * 2f - 1f
        sparkles(c, color, seconds)
        when (n) {
            0 -> folder(c, color, t, bob)
            1 -> exam(c, color, t)
            2 -> jin(c, color, seconds)
            3 -> progress(c, color, t)
            4 -> rocket(c, color, seconds, bob)
            else -> layers(c, color, t)
        }
    }

    /** من 0 لـ1 وبيرجع لـ0 بنعومة. */
    private fun swing(seconds: Float, period: Float) = (1 - cos(seconds / period * tau)) / 2
    private fun alpha(c: Int, a: Float) = (c and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)
    private fun mix(a: Int, b: Int, k: Float): Int {
        fun part(shift: Int) = (((a shr shift and 255) * (1 - k) + (b shr shift and 255) * k).toInt()) shl shift
        return (0xFF shl 24) or part(16) or part(8) or part(0)
    }

    private fun solid(color: Int): Paint { p.shader = null; p.style = Paint.Style.FILL; p.color = color; return p }
    private fun line(color: Int, width: Float): Paint {
        solid(color); p.style = Paint.Style.STROKE; p.strokeWidth = width
        p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
        return p
    }
    private fun grad(x0: Float, y0: Float, x1: Float, y1: Float, a: Int, b: Int): Paint {
        solid(-1); p.shader = LinearGradient(x0, y0, x1, y1, a, b, Shader.TileMode.CLAMP); return p
    }

    private fun box(c: Canvas, l: Float, t: Float, r: Float, b: Float, round: Float, paint: Paint) =
        c.drawRoundRect(l, t, r, b, round, round, paint)

    /** جسم أبيض بظل وحرف لامع: نفس الخامة في كل الرسومات. */
    private fun panel(c: Canvas, color: Int, l: Float, t: Float, r: Float, b: Float, round: Float) {
        box(c, l, t + 3f, r, b + 3f, round, solid(0x40000000))
        box(c, l, t, r, b, round, grad(l, t, r, b, -1, mix(-1, color, .3f)))
        box(c, l, t, r, b, round, line(alpha(-1, .9f), .7f))
    }

    private fun sparkle(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        path.reset()
        path.moveTo(x, y - r); path.quadTo(x, y, x + r, y); path.quadTo(x, y, x, y + r)
        path.quadTo(x, y, x - r, y); path.quadTo(x, y, x, y - r); path.close()
        c.drawPath(path, solid(color))
    }

    private fun check(c: Canvas, x: Float, y: Float, k: Float, color: Int, width: Float) {
        path.reset(); path.moveTo(x - 3f * k, y); path.lineTo(x - .8f * k, y + 2.3f * k); path.lineTo(x + 3.3f * k, y - 2.4f * k)
        c.drawPath(path, line(color, width))
    }

    private fun sparkles(c: Canvas, color: Int, seconds: Float) {
        val spots = floatArrayOf(6f, 9f, 94f, 13f, 6f, 114f, 94f, 112f)
        for (k in 0..3) {
            val on = swing(seconds + k * .75f, LOOP / 2)
            sparkle(c, spots[k * 2], spots[k * 2 + 1], 3f + 2.5f * on, mix(color, -1, .3f + .6f * on))
        }
    }

    // 0: ملف واحد طالع منه المحاضرة والامتحان والمستوى
    private fun folder(c: Canvas, color: Int, t: Float, bob: Float) {
        val dark = mix(color, DEEP, .45f)
        box(c, 8f, 52f, 46f, 76f, 8f, solid(dark))
        box(c, 8f, 62f, 92f, 108f, 9f, solid(dark))
        fun card(x: Float, y: Float, turn: Float, icon: Int) {
            c.save(); c.translate(x, y); c.rotate(turn)
            panel(c, color, -16f, -33f, 16f, 40f, 7f)
            box(c, -16f, -33f, 16f, 40f, 7f, line(mix(color, DEEP, .25f), 2.6f)) // يفصل الكروت عن بعض في النقط
            c.translate(0f, -15f); c.scale(1.4f, 1.4f)
            val ink = mix(color, DEEP, .15f)
            when (icon) {
                0 -> {
                    c.drawCircle(0f, -2f, 8f, solid(ink))
                    path.reset(); path.moveTo(-2.5f, -6f); path.lineTo(4.2f, -2f); path.lineTo(-2.5f, 2f); path.close()
                    c.drawPath(path, solid(-1))
                }
                1 -> for (k in 0..2) {
                    check(c, -5.5f, -8f + k * 6.5f, .8f, ink, 1.6f)
                    box(c, -.5f, -9f + k * 6.5f, 8f, -6.8f + k * 6.5f, 1f, solid(alpha(ink, .45f)))
                }
                else -> for (k in 0..2) box(c, -8f + k * 6f, -1f - k * 4.5f, -3.5f + k * 6f, 7f, 1.5f, solid(ink))
            }
            c.restore()
        }
        val up = 5f * t
        card(26f - 2f * t, 52f - up * .7f, -9f - 3f * t, 2)
        card(74f + 2f * t, 52f - up * .7f, 9f + 3f * t, 1)
        card(50f, 42f - up, bob * 1.5f, 0)
        box(c, 4f, 72f, 96f, 118f, 11f, solid(0x50000000))
        box(c, 4f, 68f, 96f, 115f, 11f, grad(4f, 68f, 96f, 115f, mix(color, -1, .45f), mix(color, DEEP, .15f)))
        box(c, 4f, 68f, 96f, 115f, 11f, line(alpha(-1, .65f), 1f))
        box(c, 29f, 84f, 71f, 98f, 7f, solid(alpha(-1, .92f)))
        box(c, 37f, 89f, 63f, 93f, 2f, solid(alpha(color, .9f)))
    }

    // 1: ورقة الامتحان والعدسة: العدسة تنزل على الغلطة فتتصلح، وترجع
    private fun exam(c: Canvas, color: Int, t: Float) {
        panel(c, color, 11f, 9f, 89f, 115f, 11f)
        box(c, 32f, 3f, 68f, 17f, 7f, grad(32f, 3f, 68f, 17f, mix(color, -1, .35f), color))
        val lensY = 36f + 48f * t
        val fixed = ((t - .65f) / .2f).coerceIn(0f, 1f)
        val good = color; val bad = mix(color, DEEP, .7f)
        for (k in 0..5) {
            val y = 29f + k * 15.4f
            val wrong = k == 3
            c.drawCircle(25f, y, 6.2f, solid(if (wrong) mix(bad, good, fixed) else good))
            if (!wrong || fixed >= .5f) check(c, 25f, y, 1.1f, -1, 2.2f)
            else {
                c.drawLine(22.6f, y - 2.4f, 27.4f, y + 2.4f, line(-1, 2.2f))
                c.drawLine(27.4f, y - 2.4f, 22.6f, y + 2.4f, line(-1, 2.2f))
            }
            box(c, 36f, y - 4f, 77f, y - .5f, 1.7f, solid(alpha(color, .55f)))
            box(c, 36f, y + 2f, 62f, y + 5f, 1.5f, solid(alpha(color, .28f)))
        }
        val x = 67f
        val handle = mix(color, DEEP, .35f)
        c.drawLine(x + 12f, lensY + 12f, x + 23f, lensY + 24f, line(handle, 9f))
        c.drawCircle(x, lensY, 18f, solid(alpha(mix(color, -1, .7f), .35f)))
        c.drawCircle(x, lensY, 18f, line(handle, 5f))
        c.drawLine(x - 11f, lensY - 3f, x - 3f, lensY - 11f, line(-1, 3f))
    }

    /** 0 → 1 بنعومة ما بين [a] و[b]. */
    private fun step(p: Float, a: Float, b: Float) = ((p - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    /** فقاعة كلام بتكبر من طرف ديلها ([ax],[ay]) وتصغر تاني. */
    private inline fun bubble(c: Canvas, color: Int, k: Float, ax: Float, ay: Float,
                              l: Float, t: Float, r: Float, b: Float, inside: () -> Unit) {
        if (k <= .02f) return
        c.save(); c.translate(ax, ay); c.scale(k, k); c.translate(-ax, -ay)
        val edge = if (ay > b) b - 2f else t + 2f
        val x = ax.coerceIn(l + 14f, r - 14f)
        path.reset(); path.moveTo(x - 6f, edge); path.lineTo(ax, ay); path.lineTo(x + 6f, edge); path.close()
        c.drawPath(path, solid(mix(color, -1, .8f)))
        box(c, l, t, r, b, 11f, solid(mix(color, -1, .85f)))
        inside()
        c.restore()
    }

    // 2: محادثة بين الطالب و JIN: يسأل، JIN يفكّر ويشرح، الطالب يفهم
    private fun jin(c: Canvas, color: Int, seconds: Float) {
        val p = (seconds % LOOP) / LOOP
        val light = mix(color, -1, .8f); val soft = mix(color, -1, .45f); val dark = mix(color, DEEP, .7f)
        val end = 1 - step(p, .9f, .99f) // كل الكلام بيقفل قبل ما اللفة تعيد
        val asked = step(p, .03f, .12f) * end
        val answer = step(p, .2f, .29f) * end
        val got = step(p, .66f, .76f) * end
        val bob = sin(p * tau * 2) * 1.2f

        // JIN فوق على اليمين
        c.save(); c.translate(0f, bob)
        c.drawLine(73f, 14f, 73f, 8f, line(soft, 2.6f))
        c.drawCircle(73f, 7f, if (p in .2f.. .45f && (p * 24).toInt() % 2 == 0) 5f else 3.8f, solid(light))
        box(c, 50f, 24f, 58f, 40f, 3f, solid(soft))
        box(c, 89f, 24f, 97f, 40f, 3f, solid(soft))
        box(c, 63f, 48f, 85f, 58f, 5f, solid(soft))
        box(c, 55f, 13f, 92f, 50f, 13f, solid(light))
        box(c, 60f, 20f, 87f, 43f, 8f, solid(dark))
        val blink = if (p in .48f.. .51f || p in .82f.. .85f) .25f else 1f
        for (x in floatArrayOf(68f, 79f)) box(c, x - 2.6f, 29f - 4f * blink, x + 2.6f, 29f + 4f * blink, 2.6f, solid(light))
        val talking = p in .45f.. .66f && (p * 36).toInt() % 2 == 0
        if (talking) box(c, 70f, 34f, 77f, 39f, 2.5f, solid(light))
        else c.drawLine(70f, 36f, 77f, 36f, line(light, 2.2f))
        c.restore()

        // الطالب تحت على الشمال
        box(c, 4f, 93f, 46f, 117f, 14f, solid(color))
        box(c, 20f, 87f, 30f, 98f, 4f, solid(soft))
        c.drawCircle(25f, 75f, 17f, solid(dark)) // الشعر
        c.drawCircle(25f, 79f, 14f, solid(light))
        box(c, 11f, 64f, 39f, 72f, 4f, solid(dark))
        c.drawCircle(19.5f, 78f, 2.4f, solid(dark)); c.drawCircle(30.5f, 78f, 2.4f, solid(dark))
        if (got > .5f) { path.reset(); path.moveTo(19f, 84f); path.quadTo(25f, 91f, 31f, 84f); c.drawPath(path, line(dark, 2.4f)) }
        else c.drawCircle(25f, 86f, 2.2f, solid(dark))

        // سؤال الطالب: علامة استفهام بتتحوّل لمبة لما يفهم
        bubble(c, color, asked, 23f, 57f, 4f, 9f, 43f, 48f) {
            val q = 1 - step(p, .64f, .71f) * end
            if (q > .05f) {
                c.save(); c.translate(23.5f, 28.5f); c.scale(q, q)
                path.reset(); path.moveTo(-8f, -6f); path.cubicTo(-8f, -16f, 9f, -16f, 9f, -6f); path.cubicTo(9f, 0f, 0f, 0f, 0f, 6f)
                c.drawPath(path, line(dark, 4.6f)); c.drawCircle(0f, 13f, 2.8f, solid(dark))
                c.restore()
            }
            if (got > .05f) {
                c.save(); c.translate(23.5f, 27f); c.scale(got, got)
                c.drawCircle(0f, -2f, 9f, solid(color))
                box(c, -4.5f, 6f, 4.5f, 13f, 2f, solid(dark))
                for (k in 0..4) {
                    val a = tau / 2 + k * tau / 8
                    c.drawLine(cos(a) * 12f, -2f + sin(a) * 12f, cos(a) * 16f, -2f + sin(a) * 16f, line(color, 2.2f))
                }
                c.restore()
            }
        }

        // رد JIN: نقط الكتابة وبعدين الشرح سطر سطر وعلامة صح
        bubble(c, color, answer, 73f, 61f, 49f, 68f, 97f, 114f) {
            if (p < .45f) for (k in 0..2) {
                val up = max(0f, sin(p * tau * 9 - k * .9f))
                c.drawCircle(61f + k * 12f, 91f - 4f * up, 3.8f, solid(mix(color, DEEP, .15f + k * .15f)))
            } else {
                val widths = floatArrayOf(36f, 30f, 34f)
                for (k in 0..2) {
                    val w = widths[k] * step(p, .45f + k * .06f, .52f + k * .06f)
                    if (w > 2f) box(c, 91f - w, 76f + k * 9f, 91f, 80.5f + k * 9f, 2.2f, solid(if (k == 0) dark else color))
                }
                val ok = step(p, .63f, .69f)
                if (ok > .05f) { c.drawCircle(61f, 106f, 6f * ok, solid(color)); check(c, 61f, 106f, ok, -1, 2.2f) }
            }
        }
    }

    // 3: لوحة المستوى: أعمدة وسهم طالع
    private fun progress(c: Canvas, color: Int, t: Float) {
        panel(c, color, 5f, 5f, 95f, 114f, 13f)
        for (k in 0..3) box(c, 13f, 104f - k * 22f, 87f, 105f - k * 22f, .5f, solid(alpha(color, .2f)))
        val full = floatArrayOf(27f, 42f, 56f, 70f)
        for (k in 0..3) {
            val x = 13f + k * 19.7f
            val h = full[k] * (.66f + .34f * t)
            box(c, x, 104f - h, x + 15f, 104f, 5f, grad(x, 104f - h, x, 104f, mix(color, -1, .2f), mix(color, DEEP, .25f)))
        }
        val lift = 6f * t
        val trend = mix(color, DEEP, .55f)
        path.reset(); path.moveTo(18f, 61f - lift * .2f); path.lineTo(37f, 50f - lift * .5f)
        path.lineTo(56f, 46f - lift * .7f); path.lineTo(80f, 24f - lift)
        c.drawPath(path, line(trend, 4.5f))
        c.drawCircle(80f, 24f - lift, 8f, solid(trend)); c.drawCircle(80f, 24f - lift, 3.4f, solid(-1))
    }

    // 4: صاروخ التحديث
    private fun rocket(c: Canvas, color: Int, seconds: Float, bob: Float) {
        c.save(); c.translate(0f, bob * 2f)
        val flame = swing(seconds, LOOP / 8)
        fun fire(half: Float, end: Float, paint: Int) {
            path.reset(); path.moveTo(50f - half, 87f)
            path.cubicTo(50f - half, 101f, 45f, end - 6f, 50f, end)
            path.cubicTo(55f, end - 6f, 50f + half, 101f, 50f + half, 87f); path.close()
            c.drawPath(path, solid(paint))
        }
        fire(14f, 112f + 4f * flame, color)
        fire(8f, 102f + 3f * flame, mix(color, -1, .6f))
        val fin = mix(color, DEEP, .2f)
        for (side in floatArrayOf(-1f, 1f)) {
            path.reset(); path.moveTo(50f + side * 18f, 54f)
            path.quadTo(50f + side * 46f, 70f, 50f + side * 40f, 100f)
            path.lineTo(50f + side * 15f, 85f); path.close()
            c.drawPath(path, solid(fin))
        }
        path.reset(); path.moveTo(50f, 4f)
        path.cubicTo(76f, 18f, 81f, 56f, 67f, 89f); path.lineTo(33f, 89f)
        path.cubicTo(19f, 56f, 24f, 18f, 50f, 4f); path.close()
        c.drawPath(path, grad(28f, 18f, 72f, 85f, -1, mix(-1, color, .35f)))
        c.drawPath(path, line(alpha(-1, .9f), 1f))
        c.drawCircle(50f, 40f, 14f, solid(fin))
        c.drawCircle(50f, 40f, 9.5f, grad(42f, 32f, 58f, 48f, mix(color, -1, .8f), color))
        c.drawCircle(46.8f, 36.8f, 2.4f, solid(-1))
        box(c, 34f, 65f, 66f, 71f, 3f, solid(alpha(color, .85f)))
        box(c, 40f, 75f, 60f, 79f, 2f, solid(alpha(color, .5f)))
        c.restore()
    }

    // 5: طبقات التطبيق بتتركّب فوق بعض
    private fun layers(c: Canvas, color: Int, t: Float) {
        val gap = 18f + 5f * t
        fun slab(y: Float, top: Int) {
            path.reset(); path.moveTo(5f, y); path.lineTo(50f, y + 20f); path.lineTo(95f, y)
            path.lineTo(95f, y + 7f); path.lineTo(50f, y + 27f); path.lineTo(5f, y + 7f); path.close()
            c.drawPath(path, solid(mix(top, DEEP, .45f)))
            path.reset(); path.moveTo(50f, y - 20f); path.lineTo(95f, y); path.lineTo(50f, y + 20f); path.lineTo(5f, y); path.close()
            c.drawPath(path, grad(5f, y - 20f, 95f, y + 20f, mix(top, -1, .3f), top))
            c.drawPath(path, line(alpha(-1, .75f), 1f))
        }
        val tones = intArrayOf(mix(color, -1, .65f), mix(color, -1, .2f), color, mix(color, DEEP, .2f))
        for (k in 3 downTo 0) slab(57f + (k - 1.5f) * gap, tones[k])
        check(c, 50f, 57f - 1.5f * gap, 3.6f, color, 5f)
    }
}
