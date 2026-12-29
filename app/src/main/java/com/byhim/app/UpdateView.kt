@file:Suppress("DEPRECATION", "RestrictedApi")
package com.byhim.app

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.PathParser
import org.json.JSONObject
import kotlin.math.*

/** The update message (drawer of cards) and the update page, fully native. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class UpdateView(context: Context) : FrameLayout(context) {
    enum class State { AVAILABLE, CHECKING, DOWNLOADING, VERIFYING, PERMISSION, READY, INSTALLING, FAILED }

    var required = false
        set(v) { field = v; push() }
    var onPrimary: () -> Unit = {}
    var onSecondary: () -> Unit = {}
    var onCovered: (Boolean) -> Unit = {}
    var state = State.AVAILABLE
        set(v) {
            // التنزيل خلص والملف اتأكدنا منه
            if (v == State.READY && field == State.VERIFYING) Buzz.done(context)
            field = v; push()
        }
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
        set(v) { field = v; if (v != null) alpha = 0f }

    private val d = resources.displayMetrics.density
    private fun px(v: Float) = (v * d).roundToInt()

    private var opened = false
    private var key = ""
    private var items = listOf<UpdatePage.Item>()
    private var at = 0
    private var onPage = false
    private var sheetOpen = false
    private var melting = false
    private var finished = false
    private var leaving = false
    private var busy = false
    private var held = false

    private val dim = View(context)
    private val sheet = LinearLayout(context)
    private val handle = View(context)
    private val title = text(25f, 700, Color.WHITE)
    private val back = View(context)
    private val under = Card()
    private val card = Card()
    private val dots = Dots()
    private val page = UpdatePage(context)
    private val cover = Runnable { onCovered(true) }

    private fun text(size: Float, weight: Int, color: Int) = TextView(context).apply {
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, size)
        setTextColor(color)
        typeface = resources.readex(weight)
        textDirection = View.TEXT_DIRECTION_RTL
    }

    private fun round(color: Int, radius: Float, topOnly: Boolean = false) = android.graphics.drawable.GradientDrawable().apply {
        setColor(color)
        val r = radius * d
        cornerRadii = floatArrayOf(r, r, r, r, if (topOnly) 0f else r, if (topOnly) 0f else r, if (topOnly) 0f else r, if (topOnly) 0f else r)
    }

    init {
        isClickable = true // nothing behind gets touches
        dim.setBackgroundColor(Color.parseColor("#05030a"))
        dim.alpha = 0f
        dim.setOnClickListener { if (sheetOpen) later() }
        addView(dim, -1, -1)

        sheet.orientation = LinearLayout.VERTICAL
        sheet.background = round(Color.parseColor("#16121f"), 32f, true)
        sheet.isClickable = true
        sheet.visibility = INVISIBLE

        val top = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(24f), px(12f), px(24f), px(10f))
        }
        handle.background = round(0x33ffffff, 3f)
        top.addView(handle, LinearLayout.LayoutParams(px(42f), px(5f)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = px(18f) })
        title.gravity = Gravity.RIGHT
        top.addView(title, -1, -2)
        var y0 = 0f
        top.setOnTouchListener { _, e ->
            val dy = max(0f, e.rawY - y0)
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { y0 = e.rawY; sheet.animate().cancel() }
                MotionEvent.ACTION_MOVE -> sheet.translationY = dy
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    if (dy > px(90f) && !required) later() else slide(true)
            }
            true
        }
        sheet.addView(top, -1, -2)

        val stack = FrameLayout(context).apply { clipChildren = false; clipToPadding = false }
        back.background = round(Color.parseColor("#2a2338"), 34f)
        back.translationY = 24 * d; back.scaleX = .9f; back.scaleY = .9f
        stack.addView(back, -1, -1)
        stack.addView(under, -1, -1)
        stack.addView(card, -1, -1)
        listOf(under to 6f, card to 16f).forEach { (v, z) ->
            v.elevation = z * d
            v.outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, 34 * d)
                    outline.alpha = 1f
                }
            }
        }
        card.cameraDistance = 8000 * d
        rest()
        sheet.addView(stack, LinearLayout.LayoutParams(-1, 0, 1f).apply { setMargins(px(20f), px(6f), px(20f), px(26f)) })
        sheet.addView(dots, -1, px(6f))

        val go = text(17f, 700, Color.parseColor("#1c0f4a")).apply {
            text = "حدّث دلوقتي"; gravity = Gravity.CENTER
            background = round(Color.WHITE, 29f)
            setOnClickListener { Buzz.tap(context); openPage() }
        }
        sheet.addView(go, LinearLayout.LayoutParams(-1, px(58f)).apply { setMargins(px(24f), px(10f), px(24f), px(18f)) })
        sheet.setOnApplyWindowInsetsListener { v, insets -> v.setPadding(0, 0, 0, insets.systemWindowInsetBottom); insets }
        addView(sheet, LayoutParams(-1, -2, Gravity.BOTTOM))

        page.visibility = INVISIBLE
        page.alpha = 0f
        page.button.setOnClickListener { Buzz.tap(context); press() }
        addView(page, -1, -1)
        card.setOnTouchListener(Swipe())
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val h = MeasureSpec.getSize(heightSpec)
        sheet.layoutParams.height = min(h, max((h * .74f).toInt(), px(480f)))
        super.onMeasure(widthSpec, heightSpec)
    }

    /** A notification tap skips the message and goes to the update page. */
    fun openNow() { opened = true; push() }

    private var pending = false
    private fun push() {
        if (pending) return
        pending = true
        post { pending = false; render() }
    }

    private fun render() {
        val old = from
        val fresh = toVersion + changelog + old.orEmpty()
        if (fresh != key && !melting) {
            key = fresh
            val json = runCatching { JSONObject(changelog) }.getOrNull()
            val lines = changelog.split("\n").filter { it.isNotBlank() }
            val list = json?.optJSONArray("items")?.let { a ->
                (0 until a.length()).mapNotNull { a.optJSONObject(it) }
                    .map { parseTag(it.optString("tag")).let { (name, color) ->
                        UpdatePage.Item(name, it.optString("title"), it.optString("text"), color) } }
            } ?: lines.drop(1).map { UpdatePage.Item("جديد", it, "") }
            items = list.filter { it.title.isNotEmpty() }.ifEmpty { listOf(UpdatePage.Item("إصلاح", "تحسينات وإصلاحات", "")) }
            at = 0
            draw()
            title.text = "الجديد في $toVersion"
            val head = if (json != null) json.optString("title") else lines.firstOrNull().orEmpty()
            page.texts(head.ifEmpty { "تحديث جديد" }, json?.optString("intro").orEmpty())
            page.items(items, toVersion)
            page.number.show(old ?: toVersion)
            if (old != null && !melting) welcome(old)
        }
        if (melting) return
        if (opened || state != State.AVAILABLE) openPage()
        else if (!sheetOpen && !onPage) {
            sheetOpen = true
            postDelayed({ if (sheetOpen) { sheet.visibility = VISIBLE; sheet.translationY = sheet.height * 1.05f; slide(true) } }, 60)
        }
        handle.visibility = if (required) GONE else VISIBLE

        val percent = floor(fraction * 100).toInt()
        val label = when (state) {
            State.AVAILABLE -> "حدّث"
            State.CHECKING -> "ثواني…"
            State.DOWNLOADING -> "بينزّل $percent%"
            State.VERIFYING -> "بنتأكد من الملف…"
            State.PERMISSION -> "افتح الإعدادات"
            State.READY -> "ثبّت دلوقتي"
            State.INSTALLING -> "جاري التثبيت…"
            State.FAILED -> "جرّب تاني"
        }
        page.action(label, toVersion)
        page.progress(
            if (state == State.DOWNLOADING) fraction else 1f,
            state == State.CHECKING || state == State.VERIFYING || state == State.INSTALLING)
        page.button.contentDescription = "$label. $detail"
        page.lit(when (state) {
            State.VERIFYING, State.PERMISSION, State.READY, State.INSTALLING -> items.size
            State.DOWNLOADING -> floor(fraction * (items.size + 1)).toInt()
            else -> 0
        })
    }

    /** After an update: fade in, then drop the page in and melt the number. */
    private fun welcome(old: String) {
        melting = true
        val new = toVersion
        page.wide()
        page.themed(false)
        page.texts("بنحدّث…", "من $old إلى $new")
        page.action("ثواني…", new)
        page.progress(1f, true)
        openPage()
    }

    private fun start(old: String) {
        val new = toVersion
        items.indices.forEach { i -> postDelayed({ page.lit(i + 1) }, 1200L + i * 450L) }
        page.melt(old, new) {
            page.texts("أهلاً في $new", "اتحدّثت من $old إلى $new، وكل حاجة جاهزة.")
            page.action("ادخل التطبيق", new)
            page.progress(1f, false)
            page.themed(true)
            finished = true
            Buzz.done(context)
        }
    }

    private fun openPage() {
        if (onPage) return
        onPage = true
        sheetOpen = false
        slide(false)
        page.visibility = VISIBLE
        val old = from
        if (old == null) {
            page.animate().alpha(1f).setDuration(250).start()
            val seen = context.getSharedPreferences("byhim_update_state", android.content.Context.MODE_PRIVATE)
            if (seen.getString("entered", null) != toVersion) {
                seen.edit().putString("entered", toVersion).apply()
                page.prepare()
                page.enter()
            }
        } else {
            page.prepare()
            page.alpha = 1f
            // Wait for the first real frame before moving anything.
            post {
                animate().alpha(1f).setDuration(350).start()
                page.enter()
                start(old)
            }
        }
        postDelayed(cover, 600)
    }

    private fun press() {
        if (melting) {
            if (finished) later()
        } else if (state != State.DOWNLOADING && state != State.CHECKING && state != State.VERIFYING && state != State.INSTALLING) onPrimary()
    }

    private fun slide(up: Boolean) {
        dim.animate().alpha(if (up) .55f else 0f).setDuration(400).start()
        sheet.animate().translationY(if (up) 0f else sheet.height * 1.05f).setDuration(550)
            .setInterpolator(PathInterpolator(.2f, .9f, .25f, 1f)).start()
    }

    /** "Later" / "enter the app": leave with the same fade and slight zoom. */
    private fun later() {
        if (leaving || (required && !melting)) return
        leaving = true
        val wait = if (sheetOpen) 450L else 0L
        if (sheetOpen) { sheetOpen = false; slide(false) }
        postDelayed({
            removeCallbacks(cover)
            onCovered(false)
            animate().alpha(0f).scaleX(1.05f).scaleY(1.05f).setDuration(450)
                .setInterpolator(DecelerateInterpolator()).withEndAction { onSecondary() }.start()
        }, wait)
    }

    private fun draw() {
        card.item = items[at % items.size]
        under.item = items[(at + 1) % items.size]
        // One card: nothing behind it, no dots, nothing to animate.
        val many = items.size > 1
        under.visibility = if (many) VISIBLE else GONE
        back.visibility = if (many) VISIBLE else GONE
        dots.visibility = if (many) VISIBLE else INVISIBLE
        dots.restart()
    }

    private fun rest() {
        card.translationX = 0f; card.rotation = 0f; card.rotationY = 0f
        card.scaleX = 1f; card.scaleY = 1f; card.alpha = 1f
        under.translationY = 24 * d; under.scaleX = .9f; under.scaleY = .9f; under.shade = .35f
    }

    private fun pose(x: Float) {
        val p = min(abs(x) / (160 * d), 1f)
        card.pivotX = card.width / 2f; card.pivotY = card.height * 1.2f
        val turn = (x / max(card.width, 1)).coerceIn(-1f, 1f)
        card.translationX = x; card.rotation = turn * 9f; card.rotationY = turn * -28f
        card.scaleX = 1f - .1f * p; card.scaleY = card.scaleX
        card.alpha = 1f - .6f * min(abs(turn), 1f)
        under.translationY = 24 * d * (1 - p); under.scaleX = .9f + .1f * p; under.scaleY = under.scaleX
        under.shade = .35f * (1 - p)
    }

    private fun fly(from: Float, to: Float, ms: Long, spring: Boolean, end: () -> Unit) {
        busy = true
        ValueAnimator.ofFloat(from, to).apply {
            duration = ms
            interpolator = if (spring) OvershootInterpolator(1.4f) else PathInterpolator(.3f, 0f, .2f, 1f)
            addUpdateListener { pose(it.animatedValue as Float) }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) { busy = false; end() }
            })
            start()
        }
    }

    private fun go(step: Int, start: Float = 0f) {
        if (busy) return
        val n = items.size
        under.item = items[(at + step + n) % n]
        fly(start, step * card.width * 1.2f, 480, false) { at = (at + step + n) % n; rest(); draw() }
    }

    private inner class Swipe : OnTouchListener {
        private var x0 = 0f
        private var active = false
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val dx = e.rawX - x0
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (busy || items.size < 2) return false
                    x0 = e.rawX; active = true; held = true
                    v.parent.requestDisallowInterceptTouchEvent(true)
                }
                MotionEvent.ACTION_MOVE -> if (active) {
                    under.item = items[(at + (if (dx < 0) -1 else 1) + items.size) % items.size]
                    pose(dx)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (active) {
                    active = false; held = false; dots.invalidate()
                    if (abs(dx) > 70 * d) go(sign(dx).toInt(), dx)
                    else if (abs(dx) < 8 * d && e.actionMasked == MotionEvent.ACTION_UP) go(1)
                    else fly(dx, 0f, 450, true) {}
                }
            }
            return true
        }
    }

    private inner class Dots : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var progress = 0f
        private var last = 0L

        fun restart() { progress = 0f; last = 0L; invalidate() }

        override fun onDraw(cv: Canvas) {
            if (items.isEmpty()) return
            val now = android.os.SystemClock.uptimeMillis()
            if (sheetOpen && !held && !busy && last != 0L) progress += min(now - last, 50L) / 5000f
            last = now
            val gap = 6 * d
            var x = (width - ((items.size - 1) * (6 * d + gap) + 36 * d)) / 2
            for (i in items.indices) {
                val w = if (i == at % items.size) 36 * d else 6 * d
                paint.color = 0x33ffffff
                cv.drawRoundRect(x, 0f, x + w, height.toFloat(), 3 * d, 3 * d, paint)
                if (w > 6 * d) {
                    paint.color = Color.WHITE
                    cv.drawRoundRect(x, 0f, x + w * min(progress, 1f), height.toFloat(), 3 * d, 3 * d, paint)
                }
                x += w + gap
            }
            if (progress >= 1f) { progress = 0f; post { go(1) } }
            if (sheetOpen) postInvalidateOnAnimation()
        }
    }

    private inner class Card : View(context) {
        var item: UpdatePage.Item? = null
            set(v) { if (field !== v) { field = v; contentDescription = v?.let { "${it.title}. ${it.text}" }; invalidate() } }
        var shade = 0f
            set(v) { field = v; invalidate() }
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private fun ink(size: Float, weight: Int, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).also {
            it.typeface = resources.readex(weight); it.textSize = size * d; it.color = color
        }
        private val head = ink(25f, 700, Color.parseColor("#16121f"))
        private val body = ink(15f, 500, Color.parseColor("#d916121f"))
        private val chip = ink(13f, 700, Color.WHITE)
        private val clip = Path()

        private fun block(s: String, p: TextPaint, width: Int, lines: Int) = StaticLayout.Builder.obtain(s, 0, s.length, p, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setTextDirection(TextDirectionHeuristics.RTL)
            .setLineSpacing(0f, 1.25f)
            .setMaxLines(lines).setEllipsize(android.text.TextUtils.TruncateAt.END).build()

        override fun onDraw(cv: Canvas) {
            val it = item ?: return
            val w = width.toFloat(); val h = height.toFloat()
            val (hex, data) = UpdatePage.ICONS[it.tag] ?: UpdatePage.ICONS.getValue("جديد")
            val key = Color.parseColor(it.color ?: hex)
            clip.rewind()
            clip.addRoundRect(0f, 0f, w, h, 34 * d, 34 * d, Path.Direction.CW)
            cv.clipPath(clip)
            fun part(a: Int, b: Int) = (a * .68f + b * .32f).toInt()
            val deep = Color.rgb(part(Color.red(key), 74), part(Color.green(key), 47), part(Color.blue(key), 176))
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(w * .25f, 0f, w * .75f, h, key, deep, Shader.TileMode.CLAMP)
            cv.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 26 * d; paint.color = 0x26ffffff
            cv.drawCircle(w - 35 * d, 5 * d, 92 * d, paint)
            cv.drawCircle(15 * d, h + 25 * d, 52 * d, paint)

            paint.style = Paint.Style.FILL; paint.color = Color.parseColor("#16121f")
            val cw = chip.measureText(it.tag) + 28 * d
            cv.drawRoundRect(w - 20 * d - cw, 20 * d, w - 20 * d, 50 * d, 15 * d, 15 * d, paint)
            chip.color = key; chip.textAlign = Paint.Align.CENTER
            cv.drawText(it.tag, w - 20 * d - cw / 2, 39.5f * d, chip)

            val tw = (w - 48 * d).toInt().coerceAtLeast(1)
            val t = block(it.title, head, tw, 3)
            val words = block(it.text, body, tw, 4)
            val textTop = h - 26 * d - max(words.height.toFloat(), 54 * d) - 6 * d - t.height

            // A big outline above the text, clear of the chip,, running off the left edge.
            val shape = PathParser.createPathFromPathData(data)
            val bounds = RectF().also { r -> shape.computeBounds(r, true) }
            val top = 14 * d
            val room = textTop - 16 * d - top
            if (room > 40 * d) {
                val scale = min(w * .68f / bounds.width(), room / bounds.height())
                cv.save()
                cv.translate(-bounds.width() * scale * .12f, top + (room - bounds.height() * scale) / 2)
                cv.scale(scale, scale)
                cv.translate(-bounds.left, -bounds.top)
                paint.style = Paint.Style.STROKE; paint.color = Color.parseColor("#16121f")
                paint.strokeWidth = 7 * d / scale
                paint.strokeCap = Paint.Cap.ROUND; paint.strokeJoin = Paint.Join.ROUND
                val off = 6 * d / scale
                cv.translate(off, off)
                paint.color = 0x40000000
                cv.drawPath(shape, paint)
                cv.translate(-off, -off)
                paint.color = Color.parseColor("#16121f")
                cv.drawPath(shape, paint)
                cv.restore()
            }

            cv.save()
            cv.translate(24 * d, textTop)
            t.draw(cv)
            cv.translate(0f, t.height + 6 * d)
            words.draw(cv)
            cv.restore()
            if (shade > 0) cv.drawColor(Color.argb((shade * 255).toInt(), 0, 0, 0))
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(cover)
        onCovered(false)
        super.onDetachedFromWindow()
    }
}
