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
        button.background = Fill { cv, r, p ->
            p.color = c(if (working || fill < 1f) "#2a1f55" else "#6c4ce6")
            cv.drawRoundRect(r, dp(31f), dp(31f), p)
            if (!working && fill < 1f) {
                cv.clipPath(Path().apply { addRoundRect(r, dp(31f), dp(31f), Path.Direction.CW) })
                p.color = c("#6c4ce6")
                cv.drawRect(r.right - r.width() * fill, r.top, r.right, r.bottom, p)
            }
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
        badge.setTextColor(c("#3a1d8f"))
        badge.background = Fill { cv, r, p ->
            p.color = Color.WHITE
            cv.drawRoundRect(r, r.height() / 2, r.height() / 2, p)
        }
        button.addView(action, LinearLayout.LayoutParams(0, -1, 7f))
        button.addView(badge, LinearLayout.LayoutParams(0, -1, 3f).apply { setMargins(px(7f), px(7f), px(7f), px(7f)) })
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
                addUpdateListener { fill = it.animatedValue as Float; button.background.invalidateSelf() }
                start()
            }
        } else fill = value
        button.background.invalidateSelf()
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

    /** Lights the first [count] cards. */
    fun lit(count: Int) = cards.forEachIndexed { i, card -> card.second(i < count) }

    fun items(items: List<Item>, version: String) {
        list.removeAllViews(); cards.clear()
        list.clipChildren = false; list.clipToPadding = false
        // Short cards sit side by side, long ones take the whole row. A lone half widens.
        val n = items.size
        val pattern = CharArray(n) { 'S' }
        var k = 0
        fun short(x: Item) = x.title.length <= 18 && x.text.length <= 40
        while (k < n) {
            if (k + 1 < n && short(items[k]) && short(items[k + 1])) {
                pattern[k] = 'G'; pattern[k + 1] = 'G'; k += 2
            } else { if (n == 1) pattern[k] = 'B'; k++ }
        }
        val stretch = if (n <= 3) 1f else 0f
        var row: LinearLayout? = null
        items.forEachIndexed { i, item ->
            val card = card(item, pattern[i])
            val open = row
            if (pattern[i] != 'G') {
                list.addView(card, LinearLayout.LayoutParams(-1, -2, stretch).apply { bottomMargin = px(12f) })
            } else if (open == null) {
                row = LinearLayout(context).also {
                    it.clipChildren = false; it.clipToPadding = false; it.isBaselineAligned = false
                    list.addView(it, LinearLayout.LayoutParams(-1, -2, stretch).apply { bottomMargin = px(12f) })
                    it.addView(card, LinearLayout.LayoutParams(0, -1, 1f))
                }
            } else {
                open.addView(card, LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = px(12f) })
                row = null
            }
        }
    }

    /** Every tag has its own silhouette: corners are top-left, top-right, bottom-right, bottom-left. */
    private fun silhouette(tag: String, r: RectF): Path {
        val k = when (tag) {
            "بناء" -> floatArrayOf(14f, 14f, 44f, 44f)
            "باك إند" -> floatArrayOf(10f, 48f, 10f, 48f)
            "فرونت إند" -> floatArrayOf(48f, 48f, 48f, 8f)
            "إصلاح" -> floatArrayOf(64f, 64f, 20f, 20f)
            else -> floatArrayOf(56f, 20f, 56f, 20f)
        }
        val radii = FloatArray(8) { dp(k[it / 2]) }
        return Path().apply { addRoundRect(r, radii, Path.Direction.CW) }
    }

    private fun card(item: Item, kind: Char): View {
        val (hex, data) = ICONS[item.tag] ?: ICONS.getValue("جديد")
        val key = c(item.color ?: hex)
        var on = false
        var glow = 0f
        val blend = android.animation.ArgbEvaluator()
        fun shade(a: Int, b: Int) = blend.evaluate(glow, a, b) as Int
        val path = PathParser.createPathFromPathData(data)
        val strip = kind == 'S'
        val half = kind == 'G'
        val title = label(item.title, if (half) 20f else if (strip) 25f else 30f, 700, Color.WHITE)
        val sub = label(item.text, if (half) 14f else if (strip) 16f else 18f, 400, c("#d9ffffff"))
        title.setShadowLayer(dp(8f), 0f, dp(3f), c("#66000000"))
        if (item.text.isEmpty()) sub.visibility = View.GONE
        // Strips keep the icon on the left; taller cards keep it above the words.
        val card = object : LinearLayout(context) {
            override fun onMeasure(widthSpec: Int, heightSpec: Int) {
                val w = MeasureSpec.getSize(widthSpec)
                if (strip) setPadding((w * .46f).toInt(), px(20f), px(22f), px(20f))
                else setPadding(px(18f), (w * if (half) .72f else .6f).toInt(), px(18f), px(22f))
                super.onMeasure(widthSpec, heightSpec)
            }
        }
        card.orientation = LinearLayout.VERTICAL
        card.gravity = if (strip) Gravity.CENTER_VERTICAL else Gravity.BOTTOM
        card.minimumHeight = px(if (strip) 150f else if (half) 230f else 360f)
        // A soft glow in the card's own colour.
        card.elevation = dp(14f)
        card.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                if (Build.VERSION.SDK_INT >= 30)
                    outline.setPath(silhouette(item.tag, RectF(0f, 0f, view.width.toFloat(), view.height.toFloat())))
                else outline.setRoundRect(0, 0, view.width, view.height, dp(24f))
                outline.alpha = 1f
            }
        }
        if (Build.VERSION.SDK_INT >= 28) {
            card.outlineAmbientShadowColor = key
            card.outlineSpotShadowColor = key
        }
        card.clipToPadding = false
        card.addView(title, -1, -2)
        card.addView(sub, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(6f) })
        card.background = Fill { cv, r, p ->
            val shape = silhouette(item.tag, r)
            val save = cv.save()
            cv.clipPath(shape)
            p.shader = linear(r, 160f, intArrayOf(c("#17141f"), c("#050407")), floatArrayOf(0f, 1f))
            cv.drawRect(r, p)
            p.shader = RadialGradient(r.left, r.top, r.width() * .9f,
                (key and 0x00ffffff) or 0x40000000, key and 0x00ffffff, Shader.TileMode.CLAMP)
            cv.drawRect(r, p)
            p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = dp(3f)
            p.color = key; p.alpha = 150
            cv.drawPath(shape, p)
            if (glow > 0f) {
                p.style = Paint.Style.FILL; p.color = key
                cv.drawRect(r.left, r.bottom - r.height() * glow, r.right, r.bottom, p)
            }
            // Giant hollow icon, running off the left edge.
            val space = if (strip) r.height() else title.top.toFloat()
            val size = if (strip) min(r.width() * .58f, r.height() * 1.1f) else min(r.width() * .92f, space * .96f)
            val scale = size / 24f
            cv.translate(r.left - size * .12f, r.top + (space - size) / 2)
            cv.scale(scale, scale)
            p.style = Paint.Style.STROKE; p.strokeWidth = dp(9f) / scale
            p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
            // The icon's shadow first, pushed down and to the right.
            val off = dp(7f) / scale
            cv.translate(off, off)
            p.color = c("#47000000")
            cv.drawPath(path, p)
            cv.translate(-off, -off)
            p.color = shade(Color.WHITE, c("#12101a"))
            cv.drawPath(path, p)
            cv.restoreToCount(save)
        }
        cards.add(card to { value: Boolean ->
            if (value != on) {
                on = value
                android.animation.ValueAnimator.ofFloat(glow, if (on) 1f else 0f).apply {
                    duration = 500
                    addUpdateListener {
                        glow = it.animatedValue as Float
                        title.setTextColor(shade(Color.WHITE, c("#12101a")))
                        sub.setTextColor(shade(c("#d9ffffff"), c("#d912101a")))
                        card.invalidate()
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
