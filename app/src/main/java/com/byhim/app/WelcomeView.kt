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
        private const val HOLD = 1.5f
        private const val BOOM = 2.3f

        fun showIfUpdated(activity: Activity, onClose: () -> Unit): WelcomeView? {
            val info = activity.packageManager.getPackageInfo(activity.packageName, 0)
            @Suppress("DEPRECATION") val code = info.versionCode
            val name: String = info.versionName ?: return null
            val prefs = activity.getSharedPreferences("byhim_update_state", Context.MODE_PRIVATE)
            val seen = prefs.getInt("seen", 0)
            val old = prefs.getString("seenName", null)
            fun remember() = prefs.edit().putInt("seen", code).putString("seenName", name).apply()
            if (seen == code) return null
            if (info.firstInstallTime == info.lastUpdateTime) { remember(); return null }
            val parts = name.split('.')
            val before = old ?: if (parts.size == 2) parts[0] + "." + max(0, (parts[1].toIntOrNull() ?: 1) - 1) else name
            val notes = prefs.getString("notes_$code", null).orEmpty().split('\n', '|').filter { it.isNotBlank() }.take(3)
            val view = WelcomeView(activity, before, name,
                notes.ifEmpty { listOf("شكل أوضح للتحديث", "تحسينات وإصلاحات") }) { remember(); onClose() }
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
        if (!switched && time > BOOM) { switched = true; word = to; scatter(); scatter() }
        swirl = if (switched) 0f else ((time - HOLD) / (BOOM - HOLD)).coerceIn(0f, 1f).pow(2)
        c.save(); c.scale(d, d)
        scene(c)
        halo(c, if (switched) 1f else swirl, ease(time / .8f))
        val base = h - bottomInset - 28
        button.set(24f, base - 52, w - 24, base)
        if (!switched) panel(c, "نسختك", "الحالية", "لحظة… في حاجة أحلى جاية", button.top - 40,
            ease((time - .2f) / .5f) * (1 - swirl))
        else {
            val since = time - BOOM
            val top = button.top - 20 - items.size * 54
            panel(c, "نسختك", "الجديدة", "الإصدار $to، وده الجديد فيه:", top - 14, ease((since - .3f) / .6f))
            cards(c, items, top, since - .5f)
            val a = ease((since - 1.2f) / .6f)
            if (a > 0f) pill(c, button, "يلا نبدأ", a, a, down)
            burst(c, since)
        }
        c.restore()
        postInvalidateOnAnimation()
    }

    fun close() {
        (parent as? ViewGroup)?.removeView(this)
        onClose()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val inside = switched && time > BOOM + 1.2f && button.contains(e.x / d, e.y / d)
        if (e.action == MotionEvent.ACTION_DOWN) down = inside
        if (e.action == MotionEvent.ACTION_UP) { if (down && inside) close(); down = false }
        invalidate()
        return true
    }
}
