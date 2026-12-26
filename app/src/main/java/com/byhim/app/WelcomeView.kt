package com.byhim.app

import android.app.Activity
import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.ViewGroup
import kotlin.math.*

/** Current number stays for a moment, then one slow wave reveals the new one. */
class WelcomeView(
    context: Context,
    private val from: String,
    private val to: String,
    private val items: List<String>,
    private val onClose: () -> Unit
) : SceneView(context) {

    companion object {
        private const val START = 2f
        private const val LONG = 3.6f

        fun showIfUpdated(activity: Activity, onClose: () -> Unit): WelcomeView? {
            val info = activity.packageManager.getPackageInfo(activity.packageName, 0)
            @Suppress("DEPRECATION") val code = info.versionCode
            val name: String = info.versionName ?: return null
            val prefs = activity.getSharedPreferences("byhim_update_state", Context.MODE_PRIVATE)
            val old = prefs.getString("seenName", null)
            fun remember() = prefs.edit().putInt("seen", code).putString("seenName", name).apply()
            if (prefs.getInt("seen", 0) == code) return null
            if (info.firstInstallTime == info.lastUpdateTime) { remember(); return null }
            val parts = name.split('.')
            val before = old ?: if (parts.size == 2) parts[0] + "." + max(0, (parts[1].toIntOrNull() ?: 1) - 1) else name
            val notes = prefs.getString("notes_$code", null).orEmpty().split('\n', '|').filter { it.isNotBlank() }.take(3)
            val view = WelcomeView(activity, before, name,
                notes.ifEmpty { listOf("انتقال ناعم بين النسخ", "تحسينات وإصلاحات") }) { remember(); onClose() }
            activity.addContentView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            return view
        }
    }

    private val button = RectF()
    private val skip = RectF()
    private var down = false
    private var closing = false
    private val done get() = time > START + LONG

    override fun onWindowFocusChanged(focused: Boolean) {
        super.onWindowFocusChanged(focused)
        if (focused) invalidate()
    }

    private fun scene(c: Canvas) {
        val p = (time - START) / LONG
        if (p < 1f) {
            page(c, from, "نسختك الحالية", "لحظة واحدة…", time / 1.4f, button.top - 32)
            pill(c, button, "بنجهّز الجديد", time / START, ease(time / .8f), false)
        }
        wave(c, p.coerceIn(0f, 1f)) { next ->
            page(next, to, "نسختك الجديدة", items.joinToString("\n") { "• $it" }, (p - .45f) / .75f, button.top - 32)
            pill(next, button, "بندخل التطبيق…", time - START - LONG, ease((p - .75f) / .35f), down)
        }
    }

    override fun onDraw(c: Canvas) {
        // start only when the app is really on screen
        if (!hasWindowFocus() && time == 0f) { c.drawColor(Color.BLACK); return }
        tick()
        val base = h - bottomInset - 28
        button.set(24f, base - 52, w - 24, base)
        c.save(); c.scale(d, d)
        scene(c)
        chip(c, skip, "تخطي") { scene(it) }
        c.restore()
        val out = (time - START - LONG - 1f) / .45f
        if (out > 0f) alpha = (1f - out).coerceAtLeast(0f)
        if (out >= 1f && !closing) { closing = true; post { close() } }
        postInvalidateOnAnimation()
    }

    fun close() {
        (parent as? ViewGroup)?.removeView(this)
        onClose()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.x / d; val y = e.y / d
        val inside = skip.contains(x, y) || (done && button.contains(x, y))
        if (e.action == MotionEvent.ACTION_DOWN) down = inside
        if (e.action == MotionEvent.ACTION_UP) { val go = down && inside; down = false; if (go) close() }
        return true
    }
}
