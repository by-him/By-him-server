package com.byhim.app

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View

/** صفحة "التسجيل لسه في البناء" بالبيكسل آرت. */
class SoonView(context: Context) : View(context) {
    var onClose: () -> Unit = {}
    private val d = resources.displayMetrics.density
    private val raw = BitmapFactory.Options().apply { inScaled = false }
    private val sky = BitmapFactory.decodeResource(resources, R.drawable.coming, raw)
    private val jin = BitmapFactory.decodeResource(resources, R.drawable.jin_lamp, raw)
    private val pixel = Paint().apply { isFilterBitmap = false }
    private val paint = Paint()
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = resources.getFont(R.font.handjet); textAlign = Paint.Align.CENTER
        fontVariationSettings = "'wght' 700"
    }
    private val button = RectF()

    init {
        isClickable = true; isFocusable = true; isFocusableInTouchMode = true
        contentDescription = "التسجيل لسه في البناء. دوس رجوع"
        setOnKeyListener { _, code, e ->
            if (code != KeyEvent.KEYCODE_BACK) false
            else { if (e.action == KeyEvent.ACTION_UP) onClose(); true }
        }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); requestFocus() }

    override fun onDraw(c: Canvas) {
        val time = SystemClock.uptimeMillis()
        c.drawColor(Color.BLACK)
        // المشهد 180×320 بيغطي الشاشة كلها
        val s = maxOf(width / 180f, height / 320f)
        val fr = (time / 140 % 16).toInt()
        c.save(); c.translate((width - 180 * s) / 2, height - 320 * s); c.scale(s, s)
        c.drawBitmap(sky, Rect(fr * 180, 0, fr * 180 + 180, 320), Rect(0, 0, 180, 320), pixel)
        val hop = if (fr < 8) 1 else 0
        c.drawBitmap(jin, null, Rect(70, 186 - hop, 110, 264 - hop), pixel)
        fun box(x: Int, y: Int, w: Int, h: Int, color: Int) {
            paint.color = color
            c.drawRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat(), paint)
        }
        // حاجز البناء قدام JIN
        box(52, 252, 4, 22, 0xFF8A8A95.toInt()); box(124, 252, 4, 22, 0xFF8A8A95.toInt())
        for (n in 0 until 20) box(50 + n * 4, 248, 4, 10,
            if ((n + time / 300) % 4 < 2) 0xFFFFC93C.toInt() else 0xFF1B1B21.toInt())
        c.restore()

        val cx = width / 2f
        fun line(t: String, y: Float, size: Float, color: Int) {
            text.textSize = size * d; text.color = color
            text.textSize *= minOf(1f, (width - 32 * d) / text.measureText(t))
            c.drawText(t, cx, y, text)
        }
        line("التسجيل", height * .2f, 52f, Color.WHITE)
        line("لسه في البناء", height * .2f + 52 * d, 44f, 0xFFFFC93C.toInt())
        line("استنّانا قريب", height * .2f + 92 * d, 22f, 0xFFCFCBE8.toInt())

        val bottom = height - 40 * d - (rootWindowInsets?.systemWindowInsetBottom ?: 0)
        button.set(32 * d, bottom - 56 * d, width - 32 * d, bottom)
        val u = 4 * d
        paint.color = 0xFF7B68EE.toInt()
        c.drawRect(button.left + u, button.top, button.right - u, button.bottom, paint)
        c.drawRect(button.left, button.top + u, button.right, button.bottom - u, paint)
        line("رجوع", button.centerY() + 10 * d, 28f, Color.WHITE)
        postInvalidateDelayed(70)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP && button.contains(e.x, e.y)) { Buzz.tap(context); performClick(); onClose() }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}
