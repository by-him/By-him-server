@file:Suppress("DEPRECATION", "RestrictedApi")
package com.byhim.app

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.core.graphics.PathParser
import kotlin.math.*

private fun View.dp(v: Float) = v * resources.displayMetrics.density
private fun View.px(v: Float) = dp(v).roundToInt()
private fun c(hex: String) = Color.parseColor(hex)

/** CSS linear-gradient(angle, ...) over a box. */
private fun linear(r: RectF, deg: Float, colors: IntArray, stops: FloatArray): Shader {
    val a = Math.toRadians(deg.toDouble())
    val dx = sin(a).toFloat(); val dy = -cos(a).toFloat()
    val half = (abs(r.width() * dx) + abs(r.height() * dy)) / 2
    return LinearGradient(r.centerX() - dx * half, r.centerY() - dy * half,
        r.centerX() + dx * half, r.centerY() + dy * half, colors, stops, Shader.TileMode.CLAMP)
}

private class Fill(val paint: (Canvas, RectF, Paint) -> Unit) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(canvas: Canvas) { p.reset(); p.isAntiAlias = true; paint(canvas, RectF(bounds), p) }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(filter: ColorFilter?) {}
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

private fun View.label(s: String, size: Float, weight: Int, color: Int) = TextView(context).also {
    it.text = s
    it.textSize = 0f
    it.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, size)
    it.setTextColor(color)
    it.typeface = resources.readex(weight)
    it.textDirection = View.TEXT_DIRECTION_RTL
    it.gravity = Gravity.RIGHT
    it.includeFontPadding = true
    it.setLineSpacing(0f, 1.15f)
}

private val ICON_DATA = mapOf(
    "جديد" to ("#30d158" to "M12 3l1.9 5.6L19.5 10l-5.6 1.9L12 17.5l-1.9-5.6L4.5 10l5.6-1.4zM19 16v5M16.5 18.5h5"),
    "بناء" to ("#ffd60a" to "M3 21h18M6 21V8h8v13M14 12h4v9M9 11h2M9 15h2"),
    "باك إند" to ("#ff453a" to "M4 5h16v5H4zM4 14h16v5H4zM8 7.5h0M8 16.5h0"),
    "فرونت إند" to ("#0a84ff" to "M3 5h18v14H3zM3 9h18M10 12l-2 2 2 2M14 12l2 2-2 2"),
    "إصلاح" to ("#f2f2f7" to "M14.7 6.3a4 4 0 0 0-5.4 5.2L3.5 17.3a2.1 2.1 0 0 0 3 3l5.8-5.8a4 4 0 0 0 5.2-5.4l-2.6 2.6-2.6-.6-.6-2.6z"),
)

private val PATTERNS = listOf("S T", "GG TS", "GGS SGG", "SGGS GGSS", "SGGGG GGSGG", "SGGSGG GGSSGG",
    "SGGSGGS GGSGGGG", "SGGGGSGG GGSGGSGG", "SGGSGGSGG GGGGSGGGG", "SGGGGSGGGG GGSGGSGGGG")

/** The update page: hero, cards and button. */
class UpdatePage(context: Context) : FrameLayout(context) {
    class Item(val tag: String, val title: String, val text: String, val color: String? = null)
    companion object { val ICONS: Map<String, Pair<String, String>> get() = ICON_DATA }

    val number = VersionNumberView(context)
    private val heading = label("", 18f, 700, Color.WHITE)
    private val intro = label("", 12f, 300, c("#c7ffffff"))
    private val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val cards = ArrayList<Pair<View, (Boolean) -> Unit>>()
    private val action = label("", 17f, 700, Color.WHITE)
    private val badge = label("", 17f, 700, Color.WHITE)
    val button = LinearLayout(context)
    private val hero = Hero()
    private var bottomInset = 0
    private var fill = 1f
    private var working = false
    private var fillAnimator: android.animation.ValueAnimator? = null
    private var isWide = false
    private var theme = 0f

    /** false = black neon (before and during), true = purple (after the update). */
    fun themed(done: Boolean) {
        android.animation.ValueAnimator.ofFloat(theme, if (done) 1f else 0f).apply {
            duration = 700
            addUpdateListener { theme = it.animatedValue as Float; hero.invalidate() }
            start()
        }
    }

    init {
        background = Fill { cv, r, p ->
            cv.drawColor(Color.BLACK)
            fun neon(x: Float, y: Float, color: Int) {
                p.shader = RadialGradient(x, y, r.width() * .9f, color, color and 0x00ffffff, Shader.TileMode.CLAMP)
                cv.drawRect(r, p)
            }
            neon(r.right, r.height() * .55f, c("#267b5cff"))
            neon(r.left, r.bottom, c("#1f00e5ff"))
        }
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        column.addView(hero, -1, -2)
        list.setPadding(px(12f), px(12f), px(12f), px(92f))
        column.addView(list, LinearLayout.LayoutParams(-1, -2, 1f))
        addView(ScrollView(context).apply { isFillViewport = true; addView(column) }, -1, -1)

        button.layoutDirection = View.LAYOUT_DIRECTION_RTL
        // Glass like the header: its colours, the two bubbles and a lit edge.
        action.background = Fill { cv, r, p ->
            val round = r.height() / 2
            val shape = Path().apply { addRoundRect(r, round, round, Path.Direction.CW) }
            cv.save()
            cv.clipPath(shape)
            p.color = c("#f214102b")
            cv.drawRect(r, p)
            // While downloading the colours fill from the right.
            val part = if (working) 0f else fill
            cv.save()
            cv.clipRect(r.right - r.width() * part, r.top, r.right, r.bottom)
            p.color = Color.BLACK
            p.shader = linear(r, 100f, intArrayOf(c("#d93a1d8f"), c("#d97b5cff"), c("#cc4a9fe8")), floatArrayOf(0f, .55f, 1f))
            cv.drawRect(r, p)
            cv.restore()
            fun bubble(x: Float, y: Float, radius: Float, from: Int, to: Int) {
                val box = RectF(x - radius, y - radius, x + radius, y + radius)
                p.style = Paint.Style.FILL; p.color = Color.BLACK
                p.shader = linear(box, 155f, intArrayOf(from, to), floatArrayOf(0f, .85f))
                cv.drawOval(box, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = dp(1.5f)
                p.shader = linear(box, 160f, intArrayOf(c("#b3ffffff"), c("#00ffffff")), floatArrayOf(0f, .6f))
                cv.drawOval(box, p)
                p.style = Paint.Style.FILL
            }
            bubble(r.left + r.height() * .35f, r.bottom, r.height() * .8f, c("#b3c4fff4"), c("#1a63bdf0"))
            bubble(r.right - r.height() * .2f, r.top, r.height() * .7f, c("#99e3c8ff"), c("#1aa77bff"))
            p.shader = linear(r, 180f, intArrayOf(c("#59ffffff"), c("#00ffffff")), floatArrayOf(0f, .5f))
            cv.drawRect(r, p)
            cv.restore()
            p.style = Paint.Style.STROKE; p.strokeWidth = dp(1.5f); p.color = Color.BLACK
            p.shader = linear(r, 160f, intArrayOf(c("#e6ffffff"), c("#26ffffff"), c("#806fe3db")), floatArrayOf(0f, .5f, 1f))
            val edge = dp(.75f)
            cv.drawRoundRect(r.left + edge, r.top + edge, r.right - edge, r.bottom - edge, round, round, p)
        }
        button.isClickable = true
        button.setOnTouchListener { v, e ->
            val down = e.actionMasked == android.view.MotionEvent.ACTION_DOWN || e.actionMasked == android.view.MotionEvent.ACTION_MOVE
            v.scaleX = if (down) .98f else 1f; v.scaleY = v.scaleX
            false
        }
        action.gravity = Gravity.CENTER
        badge.gravity = Gravity.CENTER
        badge.textDirection = View.TEXT_DIRECTION_LTR
        badge.setTextColor(Color.WHITE)
        // The next version, in a glass pill of the same colours.
        badge.background = Fill { cv, r, p ->
            val round = r.height() / 2
            p.style = Paint.Style.FILL; p.color = c("#f214102b")
            cv.drawRoundRect(r, round, round, p)
            p.color = Color.BLACK
            p.shader = linear(r, 155f, intArrayOf(c("#b36fe3db"), c("#9963bdf0"), c("#cc7d6bff")), floatArrayOf(0f, .45f, 1f))
            cv.drawRoundRect(r, round, round, p)
            p.shader = linear(r, 180f, intArrayOf(c("#66ffffff"), c("#00ffffff")), floatArrayOf(0f, .5f))
            cv.drawRoundRect(r, round, round, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = dp(1.5f)
            p.shader = linear(r, 160f, intArrayOf(c("#e6ffffff"), c("#33ffffff")), floatArrayOf(0f, 1f))
            val edge = dp(.75f)
            cv.drawRoundRect(r.left + edge, r.top + edge, r.right - edge, r.bottom - edge, round, round, p)
        }
        button.addView(action, LinearLayout.LayoutParams(0, -1, 7f))
        button.addView(badge, LinearLayout.LayoutParams(0, -1, 3f).apply { marginStart = px(10f) })
        addView(button, LayoutParams(-1, px(66f), Gravity.BOTTOM).apply { setMargins(px(24f), 0, px(24f), px(18f)) })
    }

    fun texts(title: String, body: String) {
        heading.text = title; intro.text = body
        intro.visibility = if (body.isBlank()) View.GONE else View.VISIBLE
    }
    fun action(text: String, tag: String) { action.text = text; badge.text = tag }

    fun progress(value: Float, busy: Boolean) {
        working = busy
        fillAnimator?.cancel()
        // Glide forward while downloading; jump when the state changes.
        if (value < 1f && value > fill) {
            fillAnimator = android.animation.ValueAnimator.ofFloat(fill, value).apply {
                duration = 200
                addUpdateListener { fill = it.animatedValue as Float; action.background.invalidateSelf() }
                start()
            }
        } else fill = value
        action.background.invalidateSelf()
    }

    /** Full width headline, used by the screen shown after an update. */
    fun wide() {
        isWide = true
        intro.maxLines = 1
        intro.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP,
            (resources.displayMetrics.widthPixels / resources.displayMetrics.density * .03f).coerceIn(9f, 12f))
        hero.requestLayout()
    }

    override fun onApplyWindowInsets(insets: android.view.WindowInsets): android.view.WindowInsets {
        bottomInset = insets.systemWindowInsetBottom
        list.setPadding(px(12f), px(12f), px(12f), px(92f) + bottomInset)
        (button.layoutParams as LayoutParams).bottomMargin = px(18f) + bottomInset
        button.requestLayout()
        return super.onApplyWindowInsets(insets)
    }

    /** Hides what is about to animate in, so nothing flashes first. */
    fun prepare() {
        hero.translationY = -dp(600f)
        number.alpha = 0f
        (listOf<View>(heading, intro) + cards.map { it.first }).forEach { it.alpha = 0f }
    }

    fun enter() = post {
        hero.translationY = -hero.height * 1.05f
        hero.animate().translationY(0f).setStartDelay(100).setDuration(900)
            .setInterpolator(android.view.animation.PathInterpolator(.22f, 1f, .36f, 1f)).start()
        number.translationY = -dp(150f)
        number.animate().translationY(0f).setStartDelay(1050).setDuration(900)
            .setInterpolator(android.view.animation.PathInterpolator(.3f, 1.35f, .5f, 1f))
            .setUpdateListener { number.alpha = min(1f, it.animatedFraction / .35f); hero.invalidate() }.start()
        rise(heading, 1); rise(intro, 1)
        cards.forEachIndexed { i, card -> rise(card.first, i + 2) }
    }

    private fun rise(v: View, order: Int) {
        v.alpha = 0f
        v.translationY = dp(18f)
        v.animate().alpha(1f).translationY(0f).setStartDelay(250L + order * 120L).setDuration(800)
            .setInterpolator(android.view.animation.PathInterpolator(.32f, .72f, 0f, 1f))
            .setUpdateListener {
                if (Build.VERSION.SDK_INT >= 31) {
                    val blur = dp(8f) * (1 - it.animatedFraction)
                    v.setRenderEffect(if (blur > .5f) RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.DECAL) else null)
                }
            }.start()
    }

    fun melt(old: String, new: String, onDone: () -> Unit) {
        number.melt(old, new, onDone)
        val end = SystemClock.uptimeMillis() + 5300
        fun frame() { hero.invalidate(); if (SystemClock.uptimeMillis() < end) postOnAnimation { frame() } }
        frame()
    }

    private var wanted = 0
    private var shown = 0
    private var stepping = false
    private val step = object : Runnable {
        override fun run() {
            stepping = shown < wanted
            if (!stepping) return
            cards.getOrNull(shown++)?.second?.invoke(true)
            postDelayed(this, 420)
        }
    }

    /** Lights the first [count] cards, one after another. */
    fun lit(count: Int) {
        wanted = count.coerceIn(0, cards.size)
        if (wanted < shown) {
            shown = wanted
            cards.forEachIndexed { i, card -> card.second(i < shown) }
        }
        if (!stepping && shown < wanted) step.run()
    }

    fun items(items: List<Item>, version: String) {
        list.removeAllViews(); cards.clear()
        removeCallbacks(step); stepping = false; wanted = 0; shown = 0
        val v = (version.filter { it.isDigit() }.toLongOrNull() ?: 0L) % 2
        val pattern = PATTERNS.getOrNull(items.size - 1)?.split(" ")?.get(v.toInt())
            ?: "SGG".repeat(items.size).take(items.size).replace(Regex("G$"), "S").replace(Regex("SGS$"), "SSS")
        var row: LinearLayout? = null
        items.forEachIndexed { i, item ->
            val half = pattern[i] == 'G'
            val card = card(item, pattern[i])
            if (!half) {
                list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(10f) })
                row = null
            } else if (row == null) {
                row = LinearLayout(context).also {
                    list.addView(it, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(10f) })
                    it.addView(card, LinearLayout.LayoutParams(0, -1, 1f))
                }
            } else {
                row!!.addView(card, LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = px(10f) })
                row = null
            }
        }
    }

    private fun card(item: Item, kind: Char): View {
        val (hex, data) = ICONS[item.tag] ?: ICONS.getValue("جديد")
        val key = c(item.color ?: hex)
        var on = false
        var glow = 0f
        val blend = android.animation.ArgbEvaluator()
        fun shade(a: Int, b: Int) = blend.evaluate(glow, a, b) as Int
        val strip = kind == 'S'
        val path = PathParser.createPathFromPathData(data)
        val icon = object : View(context) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 1.8f
                strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            }
            override fun onDraw(cv: Canvas) {
                p.color = shade(key, c("#12101a"))
                cv.scale(width / 24f, height / 24f); cv.drawPath(path, p)
            }
        }
        val title = label(item.title, 16f, 500, Color.WHITE)
        val sub = label(item.text, 14f, 300, c("#c7c7cc"))
        if (item.text.isEmpty()) sub.visibility = View.GONE
        val words = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(title); addView(sub) }
        val card = LinearLayout(context)
        card.orientation = if (strip) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        card.isBaselineAligned = false
        card.clipToPadding = false
        words.clipToPadding = false
        card.gravity = if (strip) Gravity.CENTER_VERTICAL else Gravity.RIGHT
        card.addView(icon, px(32f), px(32f))
        if (!strip) card.addView(Space(context), LinearLayout.LayoutParams(1, px(14f), 1f))
        card.addView(words, LinearLayout.LayoutParams(if (strip) 0 else -1, -2, if (strip) 1f else 0f)
            .apply { if (strip) marginStart = px(14f) })
        if (kind == 'T' || kind == 'B') card.minimumHeight = px(270f)
        val big = kind == 'T' || kind == 'B'
        if (big) icon.visibility = View.INVISIBLE
        val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        card.background = Fill { cv, r, p ->
            fun tint(k: Float) = Color.rgb((Color.red(key) * k + 22 * (1 - k)).toInt(),
                (Color.green(key) * k + 22 * (1 - k)).toInt(), (Color.blue(key) * k + 26 * (1 - k)).toInt())
            p.shader = linear(r, 160f, intArrayOf(tint(.42f), tint(.16f)), floatArrayOf(0f, 1f))
            val round = if (strip) min(r.height() / 2, dp(30f)) else dp(30f)
            cv.drawRoundRect(r, round, round, p)
            p.shader = null
            p.color = key; p.alpha = (glow * 255).toInt()
            cv.drawRoundRect(r, round, round, p)
            // A tall card gets a large outline on the left, above the words, so it does not look empty.
            val room = words.top - dp(8f)
            if (big && room > dp(60f)) {
                val size = min(r.width() * .7f, room * 1.1f)
                outline.color = shade(key, c("#12101a"))
                outline.alpha = 235
                outline.strokeWidth = dp(7f) * 24f / size
                cv.save()
                cv.clipPath(Path().apply { addRoundRect(r, round, round, Path.Direction.CW) })
                cv.translate(-size * .12f, (room - size) / 2 + dp(6f))
                cv.scale(size / 24f, size / 24f)
                cv.drawPath(path, outline)
                cv.restore()
            }
        }
        val h = px(if (strip) 22f else 18f); val t = px(if (strip) 16f else 18f)
        card.setPadding(h, t, h, t)
        cards.add(card to { value: Boolean ->
            if (value != on) {
                on = value
                android.animation.ValueAnimator.ofFloat(glow, if (on) 1f else 0f).apply {
                    duration = 500
                    addUpdateListener {
                        glow = it.animatedValue as Float
                        title.setTextColor(shade(Color.WHITE, c("#12101a")))
                        sub.setTextColor(shade(c("#c7c7cc"), c("#d912101a")))
                        card.invalidate(); icon.invalidate()
                    }
                    start()
                }
            }
        })
        return card
    }

    private inner class Hero : FrameLayout(context) {
        private val brand = label("BY HIM", 17f, 400, c("#b3ffffff"))
        private val about = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        private val node = if (Build.VERSION.SDK_INT >= 31) RenderNode("glass") else null
        private val glass = Paint(Paint.ANTI_ALIAS_FLAG)

        init {
            setWillNotDraw(false)
            brand.typeface = resources.getFont(R.font.anton); brand.letterSpacing = .08f
            brand.fontVariationSettings = null
            listOf(heading to "#ffffff", intro to "#59ffffff").forEach { (view, bar) ->
                view.setPadding(0, 0, px(13f), 0)
                view.background = Fill { cv, r, p -> p.color = c(bar); cv.drawRect(r.right - dp(3f), 0f, r.right, r.bottom, p) }
            }
            about.addView(heading, -1, -2)
            about.addView(intro, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8f) })
            addView(number)
            addView(brand, LayoutParams(-2, -2, Gravity.TOP or Gravity.LEFT))
            addView(about, LayoutParams(-2, -2, Gravity.TOP or Gravity.RIGHT))
            background = Fill { cv, r, p ->
                val round = floatArrayOf(0f, 0f, 0f, 0f, dp(36f), dp(36f), dp(36f), dp(36f))
                val shape = Path().apply { addRoundRect(r, round, Path.Direction.CW) }
                p.shader = linear(r, 180f, intArrayOf(c("#000000"), c("#0d0a18")), floatArrayOf(0f, 1f))
                cv.drawPath(shape, p)
                p.shader = null
                fun spot(x: Float, y: Float, rx: Float, ry: Float, color: Int) {
                    p.color = Color.BLACK
                    p.shader = RadialGradient(0f, 0f, 1f, color, color and 0x00ffffff, Shader.TileMode.CLAMP).apply {
                        setLocalMatrix(Matrix().apply { setScale(rx * .6f, ry * .6f); postTranslate(x, y) })
                    }
                    cv.drawPath(shape, p)
                }
                // Faint neon on black.
                spot(r.width() * .15f, 0f, r.width() * .9f, r.height() * .8f, c("#4d00e5ff"))
                spot(r.width(), r.height(), r.width() * .9f, r.height() * .9f, c("#4db14cff"))
                if (theme > 0f) {
                    val a = (theme * 255).toInt()
                    p.shader = null; p.color = c("#3a1d8f"); p.alpha = a; cv.drawPath(shape, p)
                    fun tint(color: Int) = (color and 0x00ffffff) or ((Color.alpha(color) * theme).toInt() shl 24)
                    spot(r.width() * .15f, 0f, r.width() * .9f, r.height() * .8f, tint(c("#9964d2ff")))
                    spot(r.width(), r.height(), r.width() * .9f, r.height() * .9f, tint(c("#99ff6482")))
                }
            }
            // Rounded bottom corners for everything inside, glass included.
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) =
                    outline.setRoundRect(0, -px(36f), view.width, view.height, dp(36f))
            }
            clipToOutline = true
        }

        override fun onMeasure(widthSpec: Int, heightSpec: Int) {
            val w = MeasureSpec.getSize(widthSpec)
            val inset = rootWindowInsets?.systemWindowInsetTop ?: 0
            val nw = min(w - px(48f), px(400f))
            val nh = nw * 210 / 340
            val screen = resources.displayMetrics.heightPixels
            val h = max(inset + px(110f) + nh, (screen * .37f).toInt().coerceIn(px(240f), px(310f)))
            (number.layoutParams as LayoutParams).apply {
                width = nw; height = nh; gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                topMargin = inset + px(92f) + (h - inset - px(110f) - nh) / 2
            }
            (brand.layoutParams as LayoutParams).setMargins(px(20f), inset + px(23f), 0, 0)
            (about.layoutParams as LayoutParams).apply { width = if (isWide) w - px(96f) else (w * .56f).toInt(); setMargins(0, inset + px(18f), px(18f), 0) }
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
        }

        override fun dispatchDraw(canvas: Canvas) {
            super.dispatchDraw(canvas)
            val w = width.toFloat(); val h = height.toFloat()
            if (Build.VERSION.SDK_INT >= 31 && node != null && canvas.isHardwareAccelerated) {
                node.setPosition(0, 0, width, height)
                val rec = node.beginRecording()
                background.draw(rec)
                rec.translate(number.x, number.y)
                if (number.alpha > 0f) {
                    val layer = rec.saveLayerAlpha(0f, 0f, number.width.toFloat(), number.height.toFloat(),
                        (number.alpha * 255).toInt())
                    number.draw(rec)
                    rec.restoreToCount(layer)
                }
                node.endRecording()
                node.setRenderEffect(RenderEffect.createBlurEffect(dp(3f), dp(3f), Shader.TileMode.CLAMP))
            }
            circle(canvas, w * .97f, w * 1.52f - w * 1.05f, h - dp(92f), 215f,
                intArrayOf(c("#b3e3c8ff"), c("#66a77bff"), c("#00a77bff")), floatArrayOf(0f, .24f, .6f))
            circle(canvas, w, -w * .5f, h - dp(138f), 155f,
                intArrayOf(c("#e6c4fff4"), c("#b36fe3db"), c("#8063bdf0"), c("#407d6bff"), c("#007d6bff")),
                floatArrayOf(0f, .14f, .30f, .48f, .68f))
        }

        private fun circle(cv: Canvas, width: Float, left: Float, top: Float, angle: Float, colors: IntArray, stops: FloatArray) {
            val d = width * if (angle == 155f) 1.22f else 1.08f
            val r = RectF(left, top, left + d, top + d)
            val save = cv.save()
            cv.clipRect(0f, 0f, this.width.toFloat(), height.toFloat())
            cv.clipPath(Path().apply { addOval(r, Path.Direction.CW) })
            if (Build.VERSION.SDK_INT >= 31 && node != null && cv.isHardwareAccelerated) cv.drawRenderNode(node)
            glass.reset(); glass.isAntiAlias = true
            glass.shader = linear(r, angle, colors, stops)
            cv.drawOval(r, glass)
            glass.shader = linear(r, 160f, intArrayOf(c("#d9ffffff"), c("#00ffffff")), floatArrayOf(0f, .5f))
            glass.style = Paint.Style.STROKE; glass.strokeWidth = dp(3f)
            cv.drawOval(r, glass)
            cv.restoreToCount(save)
        }
    }
}
