
package com.byhim.app

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import com.google.firebase.messaging.FirebaseMessaging

class MainActivity : Activity() {

    private lateinit var intro: IntroView
    private lateinit var updateManager: UpdateManager
    private var welcome: WelcomeView? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)

        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        intro = IntroView(this)
        setContentView(intro)

        // إشعارات فورية لكل الطلاب
        PushService.createChannel(this)
        FirebaseMessaging.getInstance().subscribeToTopic(PushService.TOPIC)

        updateManager = UpdateManager(this)
        updateManager.onVisibility = { open -> intro.visibility = if (open) View.INVISIBLE else View.VISIBLE }

        welcome = WelcomeView.showIfUpdated(this) { intro.visibility = View.VISIBLE; welcome = null }
        if (welcome != null) intro.visibility = View.INVISIBLE

        Handler(Looper.getMainLooper()).postDelayed({
            if (!isFinishing && !isDestroyed) {
                updateManager.checkForUpdate()
            }
        }, 5000)
    }

    override fun onResume() {
        super.onResume()
        updateManager.resumePendingInstall()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        welcome?.let { it.close(); return }
        if (updateManager.onBack() || intro.back()) return
        @Suppress("DEPRECATION") super.onBackPressed()
    }
}
