package com.byhim.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject

/** Shows assets/update.html. Only this local file is ever loaded. */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
open class PageView(context: Context) : WebView(context) {
    var onPrimary: () -> Unit = {}
    var onSecondary: () -> Unit = {}
    var onOpened: () -> Unit = {}
    /** The system WebView crashed; the owner removes this view. */
    var onGone: () -> Unit = {}
    private var loaded = false

    init {
        setBackgroundColor(Color.TRANSPARENT)
        overScrollMode = OVER_SCROLL_NEVER
        settings.javaScriptEnabled = true
        settings.textZoom = 100
        settings.allowFileAccess = false
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                onGone()
                return true
            }
        }
        addJavascriptInterface(object {
            @JavascriptInterface fun ready() { post { loaded = true; push() } }
            @JavascriptInterface fun opened() { post { onOpened() } }
            @JavascriptInterface fun primary() { post { onPrimary() } }
            @JavascriptInterface fun secondary() { post { onSecondary() } }
        }, "byhim")
        loadUrl("file:///android_asset/update.html")
    }

    protected open fun fill(data: JSONObject) {}

    protected fun push() {
        if (!loaded) return
        val d = resources.displayMetrics.density
        val data = JSONObject()
        @Suppress("DEPRECATION")
        data.put("top", (rootWindowInsets?.systemWindowInsetTop ?: 0) / d)
        @Suppress("DEPRECATION")
        data.put("bottom", (rootWindowInsets?.systemWindowInsetBottom ?: 0) / d)
        fill(data)
        evaluateJavascript("window.render($data)", null)
    }
}

/** A message card first, then the update screen. */
class UpdateView(context: Context) : PageView(context) {
    enum class State { AVAILABLE, CHECKING, DOWNLOADING, VERIFYING, PERMISSION, READY, INSTALLING, FAILED }

    var state = State.AVAILABLE
        set(v) { field = v; push() }
    var fraction = 0f
        set(v) { field = v; push() }
    var detail = ""
        set(v) { field = v; push() }
    var toVersion = ""
        set(v) { field = v; push() }
    var changelog = ""
        set(v) { field = v; push() }

    override fun fill(data: JSONObject) {
        data.put("mode", "update").put("to", toVersion).put("changelog", changelog)
            .put("state", state.name).put("progress", (fraction * 100).toDouble()).put("detail", detail)
    }
}
