package com.byhim.app

import android.app.Activity
import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import kotlin.math.*
import kotlin.random.Random

/** Shown once after an update: the old number turns into the new one. */
class WelcomeView(
    context: Context,
    private val from: String,
    private val to: String,
    private val items: List<String>,
    private val onClose: () -> Unit
) : View(context) {

    companion object {
        fun showIfUpdated(activity: Activity, onClose: () -> Unit): WelcomeView? {
            val info = activity.packageManager.getPackageInfo(activity.packageName, 0)
            @Suppress("DEPRECATION") val code = info.versionCode
            val name: String = info.versionName ?: return null
            val prefs = activity.getSharedPreferences("byhim_update_state", Context.MODE_PRIVATE)
            val seen = prefs.getInt("seen", 0)
            val old = prefs.getString("seenName", null)
            prefs.edit().putInt("seen", code).putString("seenName", name).apply()
            if (seen == code || info.firstInstallTime == info.lastUpdateTime) return null
            val parts = name.split('.')
            val before = old ?: if (parts.size == 2) parts[0] + "." + max(0, (parts[1].toIntOrNull() ?: 1) - 1) else name
            val notes = prefs.getString("notes_$code", null).orEmpty().lines().filter { it.isNotBlank() }.take(3)
            val view = WelcomeView(activity, before, name,
                if (notes.isEmpty()) listOf("شكل أوضح للتحديث", "تحسينات وإصلاحات") else notes, onClose)
            activity.addContentView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            return view
        }
    }

    private class Dot(var x: Float, var y: Float) { var vx = 0f; var vy = 0f }

    private val d = resources.displayMetrics.density
    private val face = resources.getFont(R.font.readex)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face }
    private val button = RectF()
    private var first = emptyList<PointF>()
    private var second = emptyList<PointF>()
    private var dots = emptyList<Dot>()
    private var w = 0f
    private var h = 0f
    private var born = 0L
    private var last = 0L
    private var switched = false

    override fun onSizeChanged(nw: Int, nh: Int, ow: Int, oh: Int) {
        w = nw / d
        h = nh / d
        first = points(from, h * .25f, h * .2f)
        second = points(to, h * .23f, h * .2f)
        val count = max(first.size, second.size)
        dots = List(count) { val q = first[it % first.size]; Dot(q.x, q.y) }
    }

    private fun points(s: String, cy: Float, size: Float): List<PointF> {
        val bw = max(1, w.toInt())
        val bh = max(1, (h * .5f).toInt())
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = face; fontVariationSettings = "'wght' 700"
            color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = size
        }
        val width = p.measureText(s)
        if (width > bw * .8f) p.textSize *= bw * .8f / width
        Canvas(bmp).drawText(s, bw / 2f, cy + p.textSize * .36f, p)
        val px = IntArray(bw * bh)
        bmp.getPixels(px, 0, bw, 0, 0, bw, bh)
        bmp.recycle()
        val found = ArrayList<PointF>()
        for (y in 0 until bh step 5) for (x in 0 until bw step 5)
            if (px[y * bw + x] ushr 24 > 128) found.add(PointF(x.toFloat(), y.toFloat()))
        if (found.isEmpty()) found.add(PointF(bw / 2f, cy))
        return found
    }

    private fun ease(t: Float) = 1 - (1 - t.coerceIn(0f, 1f)).pow(3)

    private fun label(c: Canvas, s: String, x: Float, y: Float, size: Float, weight: Int, color: Int, a: Float, align: Paint.Align) {
        text.textSize = size
        text.fontVariationSettings = "'wght' $weight"
        text.color = color
        text.alpha = (a * 255).toInt()
        text.textAlign = align
        c.drawText(s, x, y, text)
    }

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        if (born == 0L) { born = now; last = now }
        val step = (now - last).coerceIn(0, 40) / 16.67f
        last = now
        val t = (now - born) / 1000f
        val bottom = (rootWindowInsets?.systemWindowInsetBottom ?: 0) / d
        c.drawColor(Color.BLACK)
        c.save()
        c.scale(d, d)

        paint.alpha = 255
        paint.shader = LinearGradient(0f, 0f, 0f, h,
            intArrayOf(0xFF19C39A.toInt(), 0xFF0B8A69.toInt(), 0xFF0E1A2B.toInt(), 0xFF05080F.toInt()),
            floatArrayOf(0f, .24f, .52f, .76f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)

        val reveal = ease((t - 1.4f) / 1.1f)
        if (reveal > 0f) {
            paint.shader = LinearGradient(0f, 0f, 0f, h,
                intArrayOf(0xFF171D3D.toInt(), 0xFF0E1A2B.toInt(), 0xFF05080F.toInt()),
                floatArrayOf(0f, .48f, .8f), Shader.TileMode.CLAMP)
            c.drawCircle(w / 2, h * .25f, reveal * hypot(w, h), paint)
        }
        paint.shader = null

        if (t > 1.4f && !switched) {
            switched = true
            dots.forEach { it.vx = (Random.nextFloat() - .5f) * 24; it.vy = (Random.nextFloat() - .5f) * 24 }
        }
        val target = if (switched) second else first
        val damp = .88f.pow(step)
        dots.forEachIndexed { k, p ->
            val q = target[k % target.size]
            p.vx = (p.vx + (q.x - p.x) * .012f * step) * damp
            p.vy = (p.vy + (q.y - p.y) * .012f * step) * damp
            p.x += p.vx * step
            p.y += p.vy * step
            paint.color = if (k % 5 == 0) 0xFFB9C8F2.toInt() else 0xFFE4ECFF.toInt()
            paint.alpha = 215
            c.drawCircle(p.x, p.y, 2f, paint)
        }

        val title = ease((t - 2.1f) / .6f)
        label(c, "نسختك اتحدّثت", w / 2, h * .44f + (1 - title) * 30, 27f, 700, Color.WHITE, title, Paint.Align.CENTER)

        items.forEachIndexed { k, s ->
            val a = ease((t - 2.35f - k * .18f) / .6f)
            val y = h * .53f + k * 56 + (1 - a) * 36
            paint.color = 0xFF19C39A.toInt()
            paint.alpha = (a * 255).toInt()
            c.drawCircle(w - 32, y - 5, 5f, paint)
            if (k < items.size - 1) {
                paint.color = Color.WHITE
                paint.alpha = (a * 45).toInt()
                c.drawRect(w - 33, y + 5, w - 31, y + 42, paint)
            }
            text.textSize = 15f
            text.fontVariationSettings = "'wght' 600"
            val line = TextUtils.ellipsize(s, text, w - 80, TextUtils.TruncateAt.END).toString()
            label(c, line, w - 52, y, 15f, 600, Color.WHITE, a, Paint.Align.RIGHT)
        }

        val show = ease((t - 3f) / .6f)
        val top = h - bottom - 78 + (1 - show) * 30
        button.set(24f, top, w - 24, top + 54)
        paint.color = 0xFF0B8A69.toInt()
        paint.alpha = (show * 255).toInt()
        c.drawRoundRect(button, 27f, 27f, paint)
        label(c, "يلا نبدأ", w / 2, button.centerY() + 5, 15f, 700, Color.WHITE, show, Paint.Align.CENTER)
        c.restore()

        if (t < 7f) postInvalidateOnAnimation()
    }

    fun close() {
        (parent as? ViewGroup)?.removeView(this)
        onClose()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP && born != 0L && SystemClock.uptimeMillis() - born > 3000 &&
            button.contains(e.x / d, e.y / d)) close()
        return true
    }
}
