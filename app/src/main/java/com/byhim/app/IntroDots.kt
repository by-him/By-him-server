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
    private var shake = 0f

    fun scatter(force: Float) { shake = force / 12f }

    fun draw(canvas: Canvas, n: Int, color: Int, time: Long, step: Float, cx: Float, cy: Float, width: Float, height: Float,
             since: Float, shown: Float, finger: PointF?) {
        if (shown <= 0f) return
        if (n != lastScene) { ox.fill(0f); oy.fill(0f); vx.fill(0f); vy.fill(0f); lastScene = n }
        val moving = android.animation.ValueAnimator.areAnimatorsEnabled()
        art.draw(n, color, if (moving) (since.coerceAtLeast(0f) * 10).toInt() else 45)
        val cell = min(width / IntroArt.W, height / IntroArt.H)
        val left = cx - cell * IntroArt.W / 2
        val top = cy - cell * IntroArt.H / 2
        val reach = cell * 9
        shake *= .9f.pow(step)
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
            // التجميع: البيكسلات بتنزل من فوق صف ورا صف
            val t = if (moving) ((since - (IntroArt.H - i / IntroArt.W) * .008f - (i * 37 % 29) * .006f) / .45f).coerceIn(0f, 1f) else 1f
            if (t < 1f) {
                val away = (1 - t).pow(3)
                x += sin(i * 12.9f) * width * .4f * away
                y -= (height * .5f + (i * 53 % 101)) * away
            }
            if (shake > .02f) { x += sin(i * 3.7f + time * .05f) * shake * cell; y += cos(i * 5.1f + time * .05f) * shake * cell }
            paint.color = c
            paint.alpha = (shown * t * 255).toInt()
            canvas.drawRect(x, y, x + cell + .25f, y + cell + .25f, paint)
        }
    }

    private companion object { const val N = IntroArt.W * IntroArt.H }
}
