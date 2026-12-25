package com.byhim.app

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View

class MainActivity : Activity() {
    private lateinit var intro: IntroView
    private lateinit var updateManager: UpdateManager

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        // Never clear SharedPreferences or user files during startup or app updates.
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        intro = IntroView(this)
        setContentView(intro)
        updateManager = UpdateManager(this)
        // Let the intro screen appear before checking for an update in the background.
        Handler(Looper.getMainLooper()).postDelayed({
            if (!isFinishing && !isDestroyed) updateManager.checkForUpdate()
        }, 5000)
    }

    override fun onResume() {
        super.onResume()
        if (::updateManager.isInitialized) updateManager.resumePendingInstall()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!intro.back()) super.onBackPressed()
    }
}
