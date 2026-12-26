package com.byhim.app

import android.app.Activity
import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.ViewGroup
import kotlin.math.*

/** Shown once after an update: the old number stays for a moment, then turns into the new one. */
class WelcomeView(
    context: Context,
    from: String,
    private val to: String,
    private val items: List<String>,
    private val onClose: () -> Unit
) : SceneView(context) {

    companion object {
        private const val HOLD = 2.8f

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
            val notes = prefs.getString("notes_$code", null).orEmpty().split('\n', '|').filter { it.isNotBlank() }.take(3)
            val view = WelcomeView(activity, before, name,
                notes.ifEmpty { listOf("شكل أوضح للتحديث", "تحسينات وإصلاحات") }, onClose)
            activity.addContentView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            return view
        }
    }

    private val button = RectF()
    private var switched = false
    private var down = false

    init { word = from }

    override fun onWindowFocusChanged(focused: Boolean) {
        super.onWindowFocusChanged(focused)
        if (focused) invalidate()
    }

    override fun onDraw(c: Canvas) {
        // wait until the app is really on screen (not behind the installer or splash)
        if (!hasWindowFocus() && time == 0f) { c.drawColor(Color.BLACK); return }
        tick()
        if (!switched && time > HOLD) { switched = true; word = to; scatter() }
        c.save(); c.scale(d, d)
        scene(c)
        val base = h - bottomInset - 28
        button.set(24f, base - 52, w - 24, base)
        if (!switched) panel(c, "نسختك", "الحالية", "بنجهّزلك الجديد…", button.top - 36,
            ease((time - .4f) / .7f) * (1 - ease((time - HOLD + .35f) / .35f)))
        else {
            panel(c, "نسختك", "الجديدة", items.joinToString("\n") { "• $it" }, button.top - 36, ease((time - HOLD - .3f) / .8f))
            val a = ease((time - HOLD - 1f) / .7f)
            if (a > 0f) pill(c, button, "يلا نبدأ", a, a, down)
        }
        c.restore()
        if (time < HOLD + 5f) postInvalidateOnAnimation()
    }

    fun close() {
        (parent as? ViewGroup)?.removeView(this)
        onClose()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val inside = switched && time > HOLD + 1f && button.contains(e.x / d, e.y / d)
        if (e.action == MotionEvent.ACTION_DOWN) down = inside
        if (e.action == MotionEvent.ACTION_UP) { if (down && inside) close(); down = false }
        invalidate()
        return true
    }
}
