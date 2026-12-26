package com.byhim.app

import android.content.Context

/** A message card first, then the update screen. Drawn by PageView. */
class UpdateView(context: Context) : PageView(context) {
    enum class State { AVAILABLE, CHECKING, DOWNLOADING, VERIFYING, PERMISSION, READY, INSTALLING, FAILED }
}
