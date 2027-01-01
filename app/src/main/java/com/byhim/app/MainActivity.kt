
package com.byhim.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import com.google.firebase.messaging.FirebaseMessaging

class MainActivity : Activity() {

    private lateinit var intro: IntroView
    private lateinit var updateManager: UpdateManager
    private var welcome: UpdateView? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)

        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        // علشان مايبقاش فيه شريط أسود مكان الساعة
        if (android.os.Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.also {
            it.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        intro = IntroView(this)
        setContentView(intro)

        // إشعارات فورية لكل الطلاب
        PushService.createChannel(this)
        FirebaseMessaging.getInstance().subscribeToTopic(PushService.TOPIC)
        // Test mode was removed: leave its topic on phones that had switched it on.
        FirebaseMessaging.getInstance().unsubscribeFromTopic("testers")
        getSharedPreferences("byhim_update_state", MODE_PRIVATE).edit().remove("tester").apply()

        updateManager = UpdateManager(this)
        updateManager.onVisibility = { open -> intro.visibility = if (open) View.INVISIBLE else View.VISIBLE }

        updateManager.isBlocked = { welcome != null }
        intro.onCheck = { updateManager.checkNow { intro.checked(it) } }
        updateManager.onShow = { it?.let { v -> addContentView(v, android.view.ViewGroup.LayoutParams(-1, -1)) } }
        intro.onEnter = {
            intro.visibility = View.GONE
            val full = android.view.ViewGroup.LayoutParams(-1, -1)
            if (getSharedPreferences("byhim_student", MODE_PRIVATE).contains("qr")) {
                addContentView(StudentView(this), full)
            } else {
                var entry: EntryView? = null
                entry = EntryView(this) {
                    (entry?.parent as? android.view.ViewGroup)?.removeView(entry)
                    addContentView(StudentView(this), full)
                }
                addContentView(entry, full)
            }
        }
        showUpdated()
        if (state == null) updateFromNotification(intent)

        Handler(Looper.getMainLooper()).postDelayed({
            if (!isFinishing && !isDestroyed) {
                updateManager.checkForUpdate()
            }
        }, 1500)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        updateFromNotification(intent)
    }

    /** First launch after installing an update. */
    private fun showUpdated() {
        val info = packageManager.getPackageInfo(packageName, 0)
        @Suppress("DEPRECATION") val code = info.versionCode
        val name = info.versionName ?: return
        val prefs = getSharedPreferences("byhim_update_state", MODE_PRIVATE)
        if (prefs.getInt("seen", 0) == code) return
        val old = prefs.getString("seenName", null)
        prefs.edit().putInt("seen", code).putString("seenName", name).apply()
        if (info.firstInstallTime == info.lastUpdateTime || old == null) return
        val view = UpdateView(this)
        view.from = old
        view.onCovered = { intro.visibility = if (it) View.INVISIBLE else View.VISIBLE }
        view.toVersion = name
        view.changelog = prefs.getString("notes_$code", null).orEmpty()
        view.onSecondary = {
            (view.parent as? android.view.ViewGroup)?.removeView(view)
            welcome = null
            updateManager.checkForUpdate() // it was blocked while this screen was open
        }
        welcome = view
        intro.visibility = View.INVISIBLE // the intro plays when this screen is closed
        addContentView(view, android.view.ViewGroup.LayoutParams(-1, -1))
    }

    /** A tap on an update notification opens the update page. */
    private fun updateFromNotification(from: Intent) {
        if (from.getStringExtra("update") != "1" || from.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        from.removeExtra("update")
        updateManager.openUpdate()
    }

    override fun onResume() {
        super.onResume()
        updateManager.resumePendingInstall()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        welcome?.let { it.onSecondary(); return }
        if (updateManager.onBack()) return
        // Do not page through the intro hidden behind a forced update.
        if (!updateManager.isShowing && intro.back()) return
        @Suppress("DEPRECATION") super.onBackPressed()
    }
}
