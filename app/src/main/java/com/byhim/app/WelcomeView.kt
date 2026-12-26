package com.byhim.app

import android.app.Activity
import android.content.Context
import android.view.ViewGroup
import kotlin.math.max

/** First launch after an update: the old number melts into the new one. */
class WelcomeView(
    context: Context,
    private val from: String,
    private val to: String,
    private val notes: String,
    private val onClose: () -> Unit
) : PageView(context) {

    companion object {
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
            val before = old ?: if (parts.size == 2) parts[0] + "." + max(0, (parts[1].toIntOrNull() ?: 1) - 1).toString().padStart(parts[1].length, '0') else name
            val notes = prefs.getString("notes_$code", null).orEmpty()
            val view = WelcomeView(activity, before, name, notes) { remember(); onClose() }
            activity.addContentView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            return view
        }
    }

    private var closed = false

    init {
        onPrimary = { close() }
        onSecondary = { close() }
        done = true
        fromVersion = from
        toVersion = to
        changelog = notes
    }

    fun close() {
        if (closed) return
        closed = true
        (parent as? ViewGroup)?.removeView(this)
        onClose()
    }
}
