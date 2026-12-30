package com.byhim.app

import android.graphics.*
import kotlin.math.*

/** بيعرض بيكسل [IntroArt]: بتتجمّع مع كل صفحة، وبتتنافر من الصباع وترجع بسوستة. */
class IntroDots {
    private val art = IntroArt()
    private val paint = Paint() // من غير anti-alias علشان البيكسل يفضل حاد
    private val ox = FloatArray(N); private val oy = FloatArray(N)
    private val vx = FloatArray(N); private val vy = FloatArray(N)
    private var lastScene = -1
    // آخر مكان ولون لكل بيكسل ظاهر، علشان يتفك ويتكوّن في الشكل الجديد
    private val lastX = FloatArray(N); private val lastY = FloatArray(N); private val lastC = IntArray(N)
    private val fromX = FloatArray(N); private val fromY = FloatArray(N); private val fromC = IntArray(N)
    private var lastCount = 0; private var fromCount = 0
    private var shake = 0f

    fun scatter(force: Float) { shake = force / 12f }

    fun draw(canvas: Canvas, n: Int, color: Int, time: Long, step: Float, cx: Float, cy: Float, width: Float, height: Float,
             since: Float, shown: Float, finger: PointF?) {
        if (shown <= 0f) return
        if (n != lastScene) {
            fromCount = lastCount
            lastX.copyInto(fromX); lastY.copyInto(fromY); lastC.copyInto(fromC)
            ox.fill(0f); oy.fill(0f); vx.fill(0f); vy.fill(0f); lastScene = n
        }
        val moving = android.animation.ValueAnimator.areAnimatorsEnabled()
        art.draw(n, color, if (moving) (since.coerceAtLeast(0f) * 10).toInt() else 45)
        val cell = min(width / IntroArt.W, height / IntroArt.H)
        val left = cx - cell * IntroArt.W / 2
        val top = cy - cell * IntroArt.H / 2
        val reach = cell * 12
        shake *= .9f.pow(step)
        var count = 0
        val dt = step.coerceAtMost(2f)
        for (i in 0 until N) {
            val bx = left + (i % IntroArt.W) * cell
            val by = top + (i / IntroArt.W) * cell
            finger?.let {
                val dx = bx + ox[i] - it.x; val dy = by + oy[i] - it.y
                val d = max(sqrt(dx * dx + dy * dy), 1f)
                if (d < reach) { val push = (1 - d / reach) * 4.5f * dt; vx[i] += dx / d * push; vy[i] += dy / d * push }
            }
            vx[i] = (vx[i] - ox[i] * .09f * dt) * .8f.pow(dt)
            vy[i] = (vy[i] - oy[i] * .09f * dt) * .8f.pow(dt)
            ox[i] += vx[i] * dt; oy[i] += vy[i] * dt
            val c = art.pixels[i]
            if (c == 0) continue
            var x = bx + ox[i]; var y = by + oy[i]
            var tint = c
            var seen = 1f
            val seed = (i * 37 % 101) / 101f
            val t = if (moving) ((since - seed * .25f) / .75f).coerceIn(0f, 1f) else 1f
            if (t < 1f) {
                if (fromCount > 0) {
                    // يتفك من الشكل القديم، يلف، ويركب في مكانه الجديد
                    val j = (count * 131 + 17) % fromCount
                    val e = t * t * (3 - 2 * t)
                    val burst = sin(e * PI.toFloat()) * cell * (6 + seed * 14)
                    val a = i * 2.399f + e * 3f
                    x = fromX[j] + (x - fromX[j]) * e + cos(a) * burst
                    y = fromY[j] + (y - fromY[j]) * e + sin(a) * burst
                    tint = blend(fromC[j], c, e)
                } else {
                    val away = (1 - t).pow(3)
                    x += sin(i * 12.9f) * width * .5f * away
                    y -= (height * .5f + (i * 53 % 101)) * away
                    seen = t
                }
            }
            if (shake > .02f) { x += sin(i * 3.7f + time * .05f) * shake * cell * .5f; y += cos(i * 5.1f + time * .05f) * shake * cell * .5f }
            lastX[count] = x; lastY[count] = y; lastC[count] = tint; count++
            paint.color = tint
            paint.alpha = (shown * seen * 255).toInt()
            canvas.drawRect(x, y, x + cell + .25f, y + cell + .25f, paint)
        }
        lastCount = count
    }

    private fun blend(a: Int, b: Int, k: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt())

    private companion object { const val N = IntroArt.W * IntroArt.H }
}
