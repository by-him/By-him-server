package com.byhim.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator

/** Cold start: the app grows out of its icon, then hands over to the BY HIM animation. */
class OpenView(context: Context, private val reveal: () -> Unit) : View(context) {
    private val back = context.getDrawable(R.drawable.ic_bg)!!
    private val logo = context.getDrawable(R.drawable.ic_fg)!!
    private val bg = context.getColor(R.color.boot_bg)
    private val window = Path()
    private var t = 0f
    private var revealed = false
    private val play = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1150
        startDelay = 80
        interpolator = LinearInterpolator()
        addUpdateListener {
            t = it.animatedValue as Float
            if (t >= .72f && !revealed) { revealed = true; reveal() }
            alpha = 1f - ((t - .72f) / .28f).coerceIn(0f, 1f)
            invalidate()
            if (t >= 1f) post { (parent as? ViewGroup)?.removeView(this@OpenView) }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        play.start()
    }

    override fun onDetachedFromWindow() {
        play.cancel()
        super.onDetachedFromWindow()
    }

    private fun ease(v: Float): Float {
        val x = v.coerceIn(0f, 1f)
        return x * x * x * (x * (x * 6 - 15) + 10)
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(bg)
        val d = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()
        // the icon dips like a press, then its window grows to fill the screen
        val press = if (t < .2f) 1f - .1f * kotlin.math.sin(t / .2f * 3.1416f) else 1f
        val grow = ease((t - .2f) / .52f)
        val side = 112 * d * press
        val halfW = (side + (w - side) * grow) / 2
        val halfH = (side + (h - side) * grow) / 2
        val round = 30 * d * (1 - grow)
        window.rewind()
        window.addRoundRect(w / 2 - halfW, h / 2 - halfH, w / 2 + halfW, h / 2 + halfH, round, round, Path.Direction.CW)
        c.save()
        c.clipPath(window)
        // adaptive icon layers are 1.5 times the visible icon
        val cover = (maxOf(halfW, halfH) * 1.5f).toInt()
        back.setBounds(width / 2 - cover, height / 2 - cover, width / 2 + cover, height / 2 + cover)
        back.draw(c)
        val mark = (side * .75f * (1 + .35f * grow)).toInt()
        logo.setBounds(width / 2 - mark, height / 2 - mark, width / 2 + mark, height / 2 + mark)
        logo.draw(c)
        c.restore()
    }
}
