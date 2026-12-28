package com.byhim.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import org.json.JSONArray
import org.json.JSONObject

/** The update message and screen, drawn by assets/update.html. */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class UpdateView(context: Context) : FrameLayout(context) {
    enum class State { AVAILABLE, CHECKING, DOWNLOADING, VERIFYING, PERMISSION, READY, INSTALLING, FAILED }

    var required = false
        set(v) { field = v; push() }
    var onPrimary: () -> Unit = {}
    var onSecondary: () -> Unit = {}
    var onCovered: (Boolean) -> Unit = {}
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
    /** Set on the first launch after installing: the old number melts into the new one. */
    var from: String? = null
        set(v) { field = v; if (v != null) web.alpha = .01f }

    private var opened = false
    private var loaded = false
    private val web = WebView(context)

    init {
        web.setBackgroundColor(0)
        // stays nearly invisible until enter() when it is the screen shown after an update
        web.settings.javaScriptEnabled = true
        web.settings.allowFileAccess = true
        web.webViewClient = object : WebViewClient() {
            // the page never navigates anywhere
            override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest) = true
        }
        web.addJavascriptInterface(Bridge(), "Native")
        web.loadUrl("file:///android_asset/update.html")
        addView(web, LayoutParams(-1, -1))
    }

    /** A notification tap skips the message and goes to the update page. */
    fun openNow() { opened = true; push() }

    private var pending = false
    private fun push() {
        if (!loaded || pending) return
        pending = true
        post {
            pending = false
            val json = JSONObject().put("state", state.name).put("fraction", fraction.toDouble()).put("detail", detail)
                .put("version", toVersion).put("changelog", changelog).put("required", required)
                .put("open", opened).put("from", from ?: JSONObject.NULL)
            web.evaluateJavascript("render($json)", null)
            if (from != null && !entered) enter()
        }
    }

    private var entered = false
    /** After an update: wait until the page is really drawn, then fade it in and start its animation. */
    private fun enter() {
        entered = true
        web.postVisualStateCallback(0, object : WebView.VisualStateCallback() {
            override fun onComplete(requestId: Long) {
                if (!isAttachedToWindow) return
                web.animate().alpha(1f).setDuration(350).start()
                web.evaluateJavascript("start()", null)
            }
        })
    }

    override fun onDetachedFromWindow() {
        onCovered(false)
        loaded = false
        web.destroy()
        super.onDetachedFromWindow()
    }

    private inner class Bridge {
        @JavascriptInterface fun ready() { post { loaded = true; push() } }
        @JavascriptInterface fun covered() { postDelayed({ if (isAttachedToWindow) onCovered(true) }, 600) }
        /** The page behind starts showing again while this one animates out. */
        @JavascriptInterface fun reveal() { post { onCovered(false) } }
        @JavascriptInterface fun later() {
            post {
                onCovered(false)
                web.animate().alpha(0f).scaleX(1.05f).scaleY(1.05f).setDuration(450)
                    .setInterpolator(android.view.animation.DecelerateInterpolator())
                    .withEndAction { onSecondary() }.start()
            }
        }
        @JavascriptInterface fun action() {
            post { if (state != State.DOWNLOADING && state != State.CHECKING && state != State.VERIFYING && state != State.INSTALLING) onPrimary() }
        }

        /** Outline of every character, so the page can draw and melt the version number. */
        @JavascriptInterface fun glyphs(text: String): String {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.typeface = resources.getFont(R.font.anton)
            paint.textSize = 240f
            val all = JSONArray()
            for (ch in text.take(8)) {
                val path = Path()
                paint.getTextPath(ch.toString(), 0, 1, 0f, 0f, path)
                path.op(Path(), Path.Op.UNION)
                val measure = PathMeasure(path, true)
                val contours = ArrayList<Pair<Float, JSONArray>>()
                val at = FloatArray(2)
                do {
                    val length = measure.length
                    if (length <= 0f) continue
                    val points = JSONArray()
                    for (k in 0 until 120) {
                        measure.getPosTan(length * k / 120, at, null)
                        points.put(JSONArray().put(at[0].toDouble()).put(at[1].toDouble()))
                    }
                    contours.add(length to points)
                } while (measure.nextContour())
                all.put(JSONObject().put("w", paint.measureText(ch.toString()).toDouble())
                    .put("c", JSONArray(contours.sortedByDescending { it.first }.map { it.second })))
            }
            return all.toString()
        }
    }
}
