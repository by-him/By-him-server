package com.byhim.app

import android.content.res.Resources
import android.graphics.*
import kotlin.math.*

private const val S = 64
private const val TOUCH_DELAY = 1000L

/** مشاهد المقدمة: فريمات بيكسل جاهزة بتتقدّم لوحدها، وبتتفك وتتجمع بين الصفحات. */
class PixelScene(private val res: Resources) {
    private val sheets = java.util.concurrent.ConcurrentHashMap<Int, Bitmap>()
    private val bounds = HashMap<Int, Rect>()
    private val grid = IntArray(S * S)
    private val ox = FloatArray(S * S); private val oy = FloatArray(S * S)
    private val vx = FloatArray(S * S); private val vy = FloatArray(S * S)
    private val paint = Paint().apply { isAntiAlias = false }
    private var page = -1
    private var left = 0f; private var top = 0f; private var cell = 0f
    private var born = 0L; private var changed = -10000L
    private var lookUntil = 0L; private var side = 1; private var wind = 0f; private var waveUntil = 0L; private var touching = false
    private val dst = RectF(); private val bgPaint = Paint().apply { isFilterBitmap = false }
    private var jumpAt = -10000L
    private val skies = java.util.concurrent.ConcurrentHashMap<Int, Bitmap>(); private var starAt = -10000L
    @Volatile private var clouds: Bitmap? = null
    private val dawn = java.util.concurrent.ConcurrentHashMap<Int, Bitmap>()

    /** مشهد لكل صفحة، واللمسة ليها رد فعل حوالين الشخصية. */
    private fun pageSky(canvas: Canvas, n: Int, time: Long, w: Float, ground: Float, shown: Float, seconds: Float) {
        fun strip() = skies.getOrPut(0) { BitmapFactory.decodeResource(res, R.drawable.sky_0, BitmapFactory.Options().apply { inScaled = false }) }
        val since = time - starAt
        val f = if (since < 1200) 8 + (since / 150).toInt() else (time / 300 % 8).toInt()
        val px = scenePx(w, ground)
        val left0 = snap(w / 2 - 90 * px)
        dst.set(left0, ground - 262 * px, left0 + 180 * px, ground + 58 * px)
        fun put(i: Int, frame: Int, alpha: Float) {
            bgPaint.alpha = (alpha * 255).toInt()
            canvas.drawBitmap(strip(), Rect(frame * 180, 0, frame * 180 + 180, 320), dst, bgPaint)
        }
        // صفحة المرج: سما ثابتة، غيوم ماشية، وشجر وزرع بيتهزوا مع الهوا
        fun meadow(alpha: Float) {
            fun layer(id: Int) = dawn.getOrPut(id) { BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false }) }
            bgPaint.alpha = (alpha * 255).toInt()
            canvas.drawBitmap(layer(R.drawable.meadow_sky), null, dst, bgPaint)
            val move = (time % 216_000) / 600f
            canvas.save(); canvas.clipRect(dst)
            for (k in 0..1) {
                val l = dst.left + (k * 360 - move) * px
                canvas.drawBitmap(layer(R.drawable.meadow_clouds), null, RectF(l, dst.top, l + 360 * px, dst.bottom), bgPaint)
            }
            canvas.restore()
            val g = (time / 320 % 8).toInt()
            canvas.drawBitmap(layer(R.drawable.meadow_tree), Rect(g * 180, 0, g * 180 + 180, 320), dst, bgPaint)
        }
        // مدرسة يابانية وساكورا، والورق بيقع
        fun school(alpha: Float) {
            fun layer(id: Int) = dawn.getOrPut(id) { BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false }) }
            bgPaint.alpha = (alpha * 255).toInt()
            canvas.drawBitmap(layer(R.drawable.school), null, dst, bgPaint)
            val g = (time / 220 % 8).toInt()
            canvas.drawBitmap(layer(R.drawable.petals), Rect(g * 180, 0, g * 180 + 180, 320), dst, bgPaint)
            if ((seconds * 9f).toInt() in 100..127) {
                val u = dst.width() / 180f
                canvas.drawBitmap(layer(R.drawable.bubble), null,
                    RectF(dst.left + 28 * u, dst.top + 108 * u, dst.left + 160 * u, dst.top + 152 * u), bgPaint)
            }
        }
        // القمر ينزل يمين، الشمس تطلع من الشمال وتلف، والقمر يرجع
        fun lake(alpha: Float) {
            fun layer(id: Int) = dawn.getOrPut(id) { BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false }) }
            val fr = seconds * 9f
            val k = (time / 330 % 8).toInt()
            val src = Rect(k * 180, 0, k * 180 + 180, 320)
            fun lin(a: Int, b: Int) = ((fr - a) / (b - a)).coerceIn(0f, 1f)
            val day = min(lin(87, 104), 1f - lin(125, 140))
            fun both(night: Int, light: Int) {
                bgPaint.alpha = (alpha * 255).toInt()
                canvas.drawBitmap(layer(night), src, dst, bgPaint)
                bgPaint.alpha = (alpha * day * 255).toInt()
                canvas.drawBitmap(layer(light), src, dst, bgPaint)
                bgPaint.alpha = (alpha * 255).toInt()
            }
            val u = dst.width() / 180f
            fun orb(id: Int, t: Float) {
                val dx = 125 * sin(t * 1.5f) * u
                val dy = 190 * (1 - cos(t * 1.5f)) * u
                canvas.drawBitmap(layer(id), null, RectF(dst.left + dx, dst.top + dy, dst.right + dx, dst.bottom + dy), bgPaint)
            }
            canvas.save(); canvas.clipRect(dst)
            both(R.drawable.lake_night_sky, R.drawable.lake_day_sky)
            orb(R.drawable.lake_moon, if (fr < 115) lin(75, 95) else lin(130, 150) - 1)
            orb(R.drawable.lake_sun, -1 + lin(84, 104) + lin(118, 140))
            if (fr >= 45 && fr < 75) canvas.drawBitmap(layer(R.drawable.score_30), null, dst, bgPaint)
            if (fr >= 152) canvas.drawBitmap(layer(R.drawable.score_100), null, dst, bgPaint)
            both(R.drawable.lake_night_land, R.drawable.lake_day_land)
            canvas.restore()
        }
        // الشط: JIN ماشي، الموجة تجيب إزازة، ولما ترجع تكشف النسخة مكتوبة على الرمل
        fun beach(alpha: Float) {
            val bmp = dawn.getOrPut(R.drawable.beach) { BitmapFactory.decodeResource(res, R.drawable.beach, BitmapFactory.Options().apply { inScaled = false }) }
            val raw = if (android.animation.ValueAnimator.areAnimatorsEnabled()) ((time - beachAt) * 120 / 7000).toInt() else 119
            val fr = if (raw < 120) raw.coerceAtLeast(0) else 96 + (raw - 120) % 24
            bgPaint.alpha = (alpha * 255).toInt()
            canvas.drawBitmap(bmp, Rect(fr * 180, 0, fr * 180 + 180, 320), dst, bgPaint)
            if (fr >= 48) sandText(canvas, fr, px, alpha)
            val jx = when {
                fr < 34 -> -44f + (fr.coerceAtLeast(0) / 33f * 56).roundToInt()
                fr < 72 -> 12f
                fr < 84 -> 12f + ((fr - 72) / 11f * 12).roundToInt()
                else -> 24f
            }
            val walking = mood == Mood.CALM && (fr < 34 || fr in 72..83)
            jin(canvas, R.drawable.jin_sun, jx, 186f - if (walking && fr / 2 % 2 == 1) 2 else 0, px, alpha)
        }
        // لسه بنبني: الشخصية و JIN مع بعض، و"قريبًا" كبيرة بنفس بيكسل المشهد
        fun coming(alpha: Float) {
            val bmp = dawn.getOrPut(R.drawable.coming) { BitmapFactory.decodeResource(res, R.drawable.coming, BitmapFactory.Options().apply { inScaled = false }) }
            val fr = if (android.animation.ValueAnimator.areAnimatorsEnabled()) (time / 140 % 16).toInt() else 0
            bgPaint.alpha = (alpha * 255).toInt()
            canvas.drawBitmap(bmp, Rect(fr * 180, 0, fr * 180 + 180, 320), dst, bgPaint)
            val guy = art(R.drawable.guy_lamp)
            posed(canvas, 0, time, dst.left + (24 + guy.width) * px, dst.top + (196 + guy.height * 2) * px, guy.height * 2 * px, alpha) {
                soonGuy(canvas, 264f - 68 - if (fr % 16 < 8) 1 else 0, px, alpha)
            }
            jin(canvas, R.drawable.jin_lamp, 112f, 186f - if ((fr + 8) % 16 < 8) 1 else 0, px, alpha)
            canvas.drawBitmap(soon, null, RectF(dst.left, dst.top + 96 * px, dst.right, dst.top + 176 * px), bgPaint)
        }
        fun show(i: Int, frame: Int, alpha: Float) = when (i) { 0 -> put(i, frame, alpha); 1 -> meadow(alpha); 2 -> school(alpha); 3 -> lake(alpha); 4 -> beach(alpha); else -> coming(alpha) }
        show(n, f, shown)
        if (n == 0) { // غيوم بتعدي ورا الشباك قدّام القمر
            val bmp = clouds ?: BitmapFactory.decodeResource(res, R.drawable.clouds_0, BitmapFactory.Options().apply { inScaled = false }).also { clouds = it }
            val c = (time / 450 % 64).toInt()
            val l = w / 2 - 48 * px; val u = ground - 218 * px
            bgPaint.alpha = (shown * 255).toInt()
            canvas.drawBitmap(bmp, Rect(c * 96, 0, c * 96 + 96, 188), RectF(l, u, l + 96 * px, u + 188 * px), bgPaint)
        }
    }

    private fun art(id: Int) = dawn.getOrPut(id) { BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false }) }

    init {
        kotlin.concurrent.thread(isDaemon = true) {
            for (n in 0..3) sheet(n)
            for (id in intArrayOf(R.drawable.meadow_sky, R.drawable.meadow_clouds, R.drawable.meadow_tree, R.drawable.school,
                R.drawable.petals, R.drawable.lake_night_sky, R.drawable.lake_day_sky, R.drawable.lake_night_land,
                R.drawable.lake_day_land, R.drawable.beach, R.drawable.coming, R.drawable.guy_lamp, R.drawable.bubble, R.drawable.jin_lamp, R.drawable.jin_sun,
                R.drawable.lake_moon, R.drawable.lake_sun, R.drawable.score_30, R.drawable.score_100)) art(id).prepareToDraw()
            val raw = BitmapFactory.Options().apply { inScaled = false }
            skies.getOrPut(0) { BitmapFactory.decodeResource(res, R.drawable.sky_0, raw) }.prepareToDraw()
            if (clouds == null) clouds = BitmapFactory.decodeResource(res, R.drawable.clouds_0, raw)
        }
    }

    private enum class Mood { CALM, LOOK, HAPPY, ASK, DIZZY, ANGRY }
    private var mood = Mood.CALM
    private var moodUntil = 0L
    private var pressAt = 0L; private var path = 0f; private var taps = 0; private var tapAt = 0L
    private var lastX = 0f; private var lastY = 0f
    private var slapAt = -10000L; private var slapHit = false
    private var paused = 0L; private var frameAt = 0L
    /** طول ما JIN مشغول بصباعك، القصة والعداد واقفين. */
    var busy = false
        private set

    /** لمسة، خبطات ورا بعض، تطويل، ودعك: كل واحدة ليها رد. */
    private fun gesture(time: Long, finger: PointF?) {
        if (finger != null) {
            if (pressAt == 0L) { pressAt = time; path = 0f } else path += hypot(finger.x - lastX, finger.y - lastY)
            lastX = finger.x; lastY = finger.y
            mood = when {
                path > 220f -> Mood.DIZZY
                time - pressAt > 700 && path < 24f -> Mood.ASK
                else -> Mood.LOOK
            }
            moodUntil = time + if (mood == Mood.DIZZY) 1600 else 600
        } else if (pressAt != 0L) {
            if (time - pressAt < 300 && path < 24f) {
                taps = if (time - tapAt < 700) taps + 1 else 1
                tapAt = time
                mood = if (taps >= 3) Mood.ANGRY else Mood.HAPPY
                moodUntil = time + if (taps >= 3) 1600 else 900
            }
            pressAt = 0L
        }
        if (finger == null && time > moodUntil) mood = Mood.CALM
    }

    private var arrived = 0L; private var forward = true; private var hold: PointF? = null
    private val reactAt = longArrayOf(-10000L, -10000L)
    private val reaction = intArrayOf(-1, -1)
    // قلب، تعجب، سؤال، نغمة، نجمة، نوم، غضب، عرق، ضحكة، لمعة
    private val emotes = arrayOf("0101011111111110111000100", "0010000100001000000000100", "0111000010001000000000100",
        "0011000101001000110011000", "0010001110111110111001010", "1111100010001000100011111", "1101111011000001101111011",
        "0010000100011101111101110", "0101001010000001000101110", "0010000100110110010000100")
    private val emoteColors = intArrayOf(0xFFFF5C8A.toInt(), 0xFFFFD23F.toInt(), 0xFF7FD7FF.toInt(), 0xFFB99CFF.toInt(),
        0xFFFFE27A.toInt(), 0xFFFFFFFF.toInt(), 0xFFFF4655.toInt(), 0xFF5AB8FF.toInt(), 0xFFFFC27A.toInt(), 0xFFE4FBFF.toInt())

    fun cancelTouch() { pressAt = 0L; mood = Mood.CALM; moodUntil = 0L; lookUntil = 0L; hold = null }

    private var fallAt = -10000L; private var fallWho = 0; private var fallDir = -1f
    private var holdFrom = 0L; private var noteAt = -10000L; private var note = 1; private var tapX = 0f
    private var combo = 0; private var blocked = false; private var burst = false
    private val body = BooleanArray(S * S); private val back = IntArray(S * S)
    // سكربت المشاهد: (زمن، يمين، فوق، عرض، طول، ميل، علامة) لكل صفحة ولكل ضغطة
    private val scripts = arrayOf(
        arrayOf(
            floatArrayOf(0f,0f,0f,1f,1f,0f,1f,110f,0f,0f,1.12f,0.86f,0f,1f,300f,0f,5f,0.9f,1.12f,0f,1f,480f,0f,0f,1.14f,0.84f,0f,1f,620f,0f,1f,0.97f,1.03f,0f,1f,850f,0f,0f,1f,1f,0f,-1f),
            floatArrayOf(0f,0f,0f,1f,1f,0f,2f,350f,2f,0f,1f,1f,10f,2f,1100f,2f,0f,1f,1f,12f,2f,1500f,0f,0f,1f,1f,0f,-1f),
            floatArrayOf(0f,0f,0f,1f,1f,0f,6f,100f,-1f,0f,1.06f,0.95f,-4f,6f,220f,1f,0f,1f,1f,4f,6f,340f,-1f,0f,1f,1f,-3f,6f,460f,1f,0f,1f,1f,3f,6f,580f,-1f,0f,1f,1f,0f,6f,900f,0f,0f,1f,1f,0f,6f),
            floatArrayOf(0f,0f,0f,1f,1f,0f,1f,120f,0f,0f,1.15f,0.85f,0f,1f,450f,0f,3f,0.92f,1.1f,-8f,4f,800f,0f,0f,1.08f,0.92f,8f,4f,1150f,0f,0f,1f,1f,-6f,4f,1500f,0f,0f,1f,1f,3f,4f,2000f,0f,0f,1f,1f,0f,0f)),
        arrayOf(
            floatArrayOf(0f,0f,0f,1f,1f,0f,1f,120f,0f,0f,1.1f,0.9f,0f,1f,300f,0f,3f,0.94f,1.08f,-5f,1f,520f,0f,0f,1.07f,0.93f,0f,1f,800f,0f,0f,1f,1f,0f,-1f),
            floatArrayOf(0f,0f,0f,1f,1f,0f,2f,400f,4f,1f,1f,1f,-7f,2f,1000f,4f,0f,1f,1f,0f,2f,1600f,0f,0f,1f,1f,0f,2f),
            floatArrayOf(0f,0f,0f,1f,1f,0f,6f,200f,0f,2f,0.95f,1.06f,0f,6f,300f,0f,0f,1.15f,0.85f,0f,6f,500f,0f,2f,0.95f,1.06f,0f,6f,600f,0f,0f,1.15f,0.85f,0f,6f,900f,0f,0f,1f,1f,0f,6f),
            floatArrayOf(0f,0f,0f,1f,1f,0f,1f,120f,0f,0f,1.15f,0.85f,0f,1f,450f,0f,3f,0.92f,1.1f,-8f,4f,800f,0f,0f,1.08f,0.92f,8f,4f,1150f,0f,0f,1f,1f,-6f,4f,1500f,0f,0f,1f,1f,3f,4f,2000f,0f,0f,1f,1f,0f,0f)),
        arrayOf(
            floatArrayOf(0f,0f,0f,1f,1f,0f,1f,110f,0f,0f,1.12f,0.86f,0f,1f,300f,0f,5f,0.9f,1.12f,0f,1f,480f,0f,0f,1.14f,0.84f,0f,1f,620f,0f,1f,0.97f,1.03f,0f,1f,850f,0f,0f,1f,1f,0f,-1f),
            floatArrayOf(0f,0f,0f,1f,1f,0f,2f,300f,-1f,0f,1f,1f,-9f,2f,700f,1f,0f,1f,1f,9f,2f,1200f,0f,0f,1f,1f,0f,2f),
            floatArrayOf(0f,0f,0f,1f,1f,0f,6f,100f,-2f,0f,1.06f,0.95f,-4f,6f,220f,2f,0f,1f,1f,4f,6f,340f,-2f,0f,1f,1f,-3f,6f,460f,2f,0f,1f,1f,3f,6f,580f,-1f,0f,1f,1f,0f,6f,900f,0f,0f,1f,1f,0f,6f),
            floatArrayOf(0f,0f,0f,1f,1f,0f,0f,180f,0f,3f,0.94f,1.08f,-6f,0f,360f,0f,0f,1.08f,0.92f,0f,0f,540f,0f,3f,0.94f,1.08f,6f,0f,720f,0f,0f,1.08f,0.92f,0f,0f,1300f,0f,0f,1f,1f,0f,0f)),
        arrayOf(
            floatArrayOf(0f,0f,0f,1f,1f,0f,1f,150f,0f,0f,1.12f,0.82f,0f,1f,550f,0f,0f,1.12f,0.84f,0f,1f,900f,0f,0f,1f,1f,0f,-1f),
            floatArrayOf(0f,0f,0f,1f,1f,0f,2f,600f,0f,0f,0.9f,1.16f,-4f,2f,1100f,0f,0f,0.9f,1.16f,4f,2f,1450f,0f,0f,1.06f,0.94f,0f,2f,1700f,0f,0f,1f,1f,0f,-1f),
            floatArrayOf(0f,0f,0f,1f,1f,0f,6f,100f,-1f,0f,1.06f,0.95f,-4f,6f,220f,1f,0f,1f,1f,4f,6f,340f,-1f,0f,1f,1f,-3f,6f,460f,1f,0f,1f,1f,3f,6f,580f,-1f,0f,1f,1f,0f,6f,900f,0f,0f,1f,1f,0f,6f),
            floatArrayOf(0f,0f,0f,1f,1f,0f,1f,120f,0f,0f,1.15f,0.85f,0f,1f,450f,0f,3f,0.92f,1.1f,-8f,4f,800f,0f,0f,1.08f,0.92f,8f,4f,1150f,0f,0f,1f,1f,-6f,4f,1500f,0f,0f,1f,1f,3f,4f,2000f,0f,0f,1f,1f,0f,0f)))
    private var dur = 0L; private var lastMark = -1; private var markAt = 0L
    private val pose = FloatArray(7)
    private fun pose(k: FloatArray, t: Float) {
        var i = 0
        while (i + 14 < k.size && t >= k[i + 7]) i += 7
        val u = ((t - k[i]) / (k[i + 7] - k[i])).coerceIn(0f, 1f)
        val e = u * u * (3 - 2 * u)
        for (j in 1..5) pose[j] = k[i + j] + (k[i + 7 + j] - k[i + j]) * e
        pose[6] = if (t < k[k.size - 7]) k[i + 6] else -1f
    }
    private fun asleep() = page == 3 && lastFrame >= 168

    fun tap(x: Float, y: Float) {
        val time = android.os.SystemClock.uptimeMillis()
        if (page < 0 || time - arrived < TOUCH_DELAY || time - fallAt < dur || (page == 2 && time - slapAt < 1900)) return
        tapX = x; noteAt = time; lastX = x; lastY = y
        if (page >= 4) { note = 1; return }
        if (asleep()) { note = 5; return }
        val who = if (page == 2 && x > lastEyeX) 1 else 0
        // وقت خناقة السيف الاتنين راكبين على بعض: علامة بس
        val near = y > floorY - cell * 40 && y < floorY + cell * 4 && !(page == 2 && lastFrame >= 132)
        if (!near) { note = 2; lookUntil = time + 1500; return }
        // 1 يتخض وينط، 2 يستغرب، 3 يتضايق ويتهز، 4 يتفرتك ويتلم ويدوخ. بعد 5 ثواني هدوء يبدأ من الأول
        combo = if (time - fallAt < 5000 && who == fallWho) combo % 4 + 1 else 1
        fallAt = time; fallWho = who
        lookUntil = time + dur + 1500
        burst = combo == 4 && page != 2
        dur = scripts[page][combo - 1].let { it[it.size - 7] }.toLong()
        onBuzz?.invoke()
    }

    private fun emote(canvas: Canvas, k: Int, x: Float, y: Float, u: Float, alpha: Float) {
        paint.color = emoteColors[k]; paint.alpha = (alpha * 255).toInt()
        for (i in 0..24) if (emotes[k][i] == '1') {
            val l = x + (i % 5 - 2.5f) * u; val t = y + (i / 5 - 2.5f) * u
            canvas.drawRect(l, t, l + u, t + u, paint)
        }
    }

    private inline fun posed(canvas: Canvas, who: Int, time: Long, x: Float, feet: Float, size: Float, alpha: Float, body: () -> Unit) {
        val u = (time - reactAt[who]) / 1100f
        val kind = reaction[who]
        canvas.save()
        // وهو ماسك الشاشة الشخصية بتميل ناحية صباعه
        hold?.let { canvas.rotate(((it.x - x) / size * 8f).coerceIn(-8f, 8f), x, feet) }
        if (u in 0f..1f) {
            val e = sin(u * PI.toFloat()); val turn = u * 2 * PI.toFloat()
            when (kind) {
                0 -> canvas.translate(0f, -e * size * .3f)
                1 -> canvas.translate(0f, -abs(sin(turn)) * size * .18f)
                2 -> canvas.translate(sin(u * 40) * size * .07f * e, 0f)
                3 -> canvas.scale(1 + .3f * e, 1 - .3f * e, x, feet)
                4 -> canvas.scale(1 - .2f * e, 1 + .25f * e, x, feet)
                5 -> canvas.scale(cos(turn), 1f, x, feet)
                6 -> { canvas.translate(0f, -e * size * .4f); canvas.rotate(360 * ease(u), x, feet - size / 2) }
                7 -> canvas.rotate(sin(turn * 2) * 18 * e, x, feet)
                8 -> canvas.scale(1 + .3f * e, 1 + .3f * e, x, feet)
                else -> canvas.translate(sin(turn * 2) * size * .15f, -abs(sin(turn * 4)) * size * .08f)
            }
        }
        body()
        canvas.restore()
    }

    private fun jin(canvas: Canvas, id: Int, x: Float, y: Float, px: Float, alpha: Float) {
        val who = if (page >= 5) 1 else 0
        posed(canvas, who, android.os.SystemClock.uptimeMillis(), dst.left + (x + 20) * px, dst.top + (y + 78) * px, 78 * px, alpha) {
            jinBody(canvas, id, x, y, px, alpha)
        }
    }

    private fun jinBody(canvas: Canvas, id: Int, x: Float, y: Float, px: Float, alpha: Float) {
        val time = android.os.SystemClock.uptimeMillis()
        val shake = if (mood == Mood.ANGRY) (if (time / 60 % 2 == 0L) 1f else -1f) else if (mood == Mood.DIZZY) sin(time / 90f) * 3 else 0f
        val hop = if (mood == Mood.HAPPY) abs(sin((moodUntil - time) / 140f)) * 10 else 0f
        val l = dst.left + (x + shake) * px; val t = dst.top + (y - hop) * px
        val u = 2 * px // بيكسل JIN
        jinRect.set(l, t, l + 20 * u, t + 39 * u)
        if (hideJin) return
        bgPaint.alpha = (alpha * 255).toInt()
        canvas.drawBitmap(art(id), null, jinRect, bgPaint)
        var dx = 0; var dy = 0
        if (mood == Mood.LOOK || mood == Mood.ASK) {
            dx = ((lastX - (l + 10 * u)) / (30 * px)).roundToInt().coerceIn(-2, 2)
            dy = ((lastY - (t + 8 * u)) / (30 * px)).roundToInt().coerceIn(-2, 2)
        }
        paint.color = if (mood == Mood.ANGRY) 0xFFFF4655.toInt() else 0xFF7B68EE.toInt()
        paint.alpha = (alpha * 255).toInt()
        fun dot(cx: Int, cy: Int) = canvas.drawRect(l + cx * u, t + cy * u, l + (cx + 1) * u, t + (cy + 1) * u, paint)
        for ((k, ex) in intArrayOf(6, 11).withIndex()) when (mood) {
            Mood.HAPPY -> { dot(ex, 8); dot(ex + 1, 7); dot(ex + 2, 8) }
            Mood.ANGRY -> { val down = if (k == 0) 2 else 0; dot(ex + down, 8); dot(ex + 1, 8); dot(ex + 2 - down, 7) }
            Mood.DIZZY -> { val f = (time / 90 % 4).toInt(); val ring = arrayOf(0 to 0, 2 to 0, 2 to 2, 0 to 2)
                for (j in 0..2) ring[(f + j + k) % 4].let { dot(ex + it.first, 6 + it.second) } }
            else -> for (i in 0..2) for (j in 0..1) dot(ex + i + dx, 7 + j + dy)
        }
        if (mood == Mood.ASK) {
            paint.color = 0xFFFFFFFF.toInt(); paint.alpha = (alpha * 255).toInt()
            canvas.drawRect(l + 5 * u, t - 13 * u, l + 15 * u, t - 2 * u, paint)
            paint.color = 0xFF2613BF.toInt(); paint.alpha = (alpha * 255).toInt()
            for ((qx, qy) in arrayOf(8 to -11, 9 to -11, 10 to -11, 11 to -10, 11 to -9, 10 to -8, 9 to -7, 9 to -4)) dot(qx, qy)
        }
    }

    /** الشاشة التالتة: يبص لصباعك، JIN يقرّب ويديله قلم، ويرجعوا يكمّلوا كلامهم. */
    private fun slap(time: Long, finger: PointF?) {
        val t = time - slapAt
        val src = sheet(2)
        val near = when {
            t < 500 -> 0f
            t < 850 -> ease((t - 500) / 350f)
            t < 1200 -> 1f
            else -> 1f - ease((t - 1200) / 500f)
        }
        val hit = t in 850L..1150L
        if (hit && !slapHit) { slapHit = true; onBuzz?.invoke() }
        val recoil = if (hit) -3 else 0
        val move = -(near * 10).roundToInt()
        fun put(x: Int, y: Int, c: Int) { if (x in 0 until S && y in 0 until S) grid[y * S + x] = c }
        grid.fill(0)
        for (y in 0 until S) for (x in 0 until S) {
            val c = src.getPixel(x, y)
            if (c ushr 24 == 0) continue
            if (x < 30) put(x + recoil, y, c) else if (x >= 34) put(x + move, y, c)
        }
        // عيون الشخصية: على صباعك قبل القلم، وبعده مقفولة
        val skin = src.getPixel(12, 34); val ink = 0xFF1C0E30.toInt()
        val lx = if (finger == null) 1 else if (finger.x < lastEyeX) -1 else 1
        for (ex in intArrayOf(13, 18)) {
            for (i in -1..2) for (j in -1..1) put(ex + i + recoil, 32 + j, skin)
            if (t < 850) for (i in 0..1) for (j in 0..1) put(ex + i + (if (t < 500) lx else 1), 31 + j, ink)
            else for (i in 0..1) put(ex + i + recoil, 32, ink)
        }
        if (t >= 850) for (i in 0..3) for (j in 0..1) put(20 + i + recoil, 35 + j, 0xFFF0605A.toInt())
        // دراع JIN
        if (near > 0f) {
            val x0 = 44 + move; val y0 = 50
            val x1 = (x0 + (23 + recoil - x0) * near).roundToInt(); val y1 = (y0 + (35 - y0) * near).roundToInt()
            val steps = max(abs(x1 - x0), abs(y1 - y0)).coerceAtLeast(1)
            for (pass in 0..1) for (k in 0..steps) {
                val x = x0 + (x1 - x0) * k / steps; val y = y0 + (y1 - y0) * k / steps
                val r = if (pass == 0) 2 else 1
                for (i in -r..r) for (j in -r..r) put(x + i, y + j, if (pass == 0) ink else 0xFF2613BF.toInt())
            }
            for (i in -2..1) for (j in -3..2) put(x1 + i, y1 + j, if (i == -2 || i == 1 || j == -3 || j == 2) ink else 0xFFE8E4FF.toInt())
        }
        if (hit) for ((sx, sy) in arrayOf(27 to 26, 30 to 31, 26 to 42)) for (i in -2..2) {
            put(sx + i, sy, 0xFFFFC83C.toInt()); put(sx, sy + i, 0xFFFFC83C.toInt())
        }
    }
    private var lastEyeX = 0f
    /** عيون مفتوحة رايحة ناحية الصباع. اللي قاعد بضهره بيلف وشه. */
    private fun lookAtFinger(n: Int, frame: Int) {
        val skin = 0xFFFDD3AE.toInt(); val ink = 0xFF1C0E30.toInt()
        val lx = if (lastX < left + cell * 20) -1 else if (lastX > left + cell * 44) 1 else 0
        if (n == 3) {
            // ضهره لينا: يلف وشه (بس وهو قاعد عادي)
            if (frame in 48..71) return
            val src = sheet(n)
            fun head(f: Int) = (20 until S).firstOrNull { src.getPixel(f * S + 32, it) ushr 24 != 0 } ?: 29
            val dy = head(frame) - head(0)
            for (x in 27..38) for (y in 35..42) grid[(y + dy) * S + x] = skin
            for (ex in intArrayOf(29, 35)) for (i in 0..1) for (j in 0..1) grid[(38 + dy + j) * S + ex + lx + i] = ink
            return
        }
        val xs = if (n == 1) 19..46 else if (n == 2) 2..29 else 8..38
        val first = (19 until S).firstOrNull { y -> xs.count { grid[y * S + it] == skin } >= 5 } ?: return
        val eyes = ArrayList<Int>()
        for (y in first + 1..min(first + 6, S - 2)) for (x in xs) {
            val i = y * S + x; val c = grid[i]
            if (c != skin && c ushr 24 != 0 && (grid[i - 1] == skin || grid[i - 2] == skin) &&
                (grid[i + 1] == skin || grid[i + 2] == skin) && (grid[i - S] == skin || grid[i - 2 * S] == skin)) eyes.add(i)
        }
        val colors = eyes.map { grid[it] }
        for (i in eyes) grid[i] = skin
        for ((k, i) in eyes.withIndex()) grid[i + lx] = colors[k]
    }

    private fun soonGuy(canvas: Canvas, y: Float, px: Float, alpha: Float) {
        val bmp = art(R.drawable.guy_lamp)
        val u = 2 * px
        val l = dst.left + 24 * px; val t = dst.top + y * px
        bgPaint.alpha = (alpha * 255).toInt()
        canvas.drawBitmap(bmp, null, RectF(l, t, l + bmp.width * u, t + bmp.height * u), bgPaint)
        if (mood == Mood.CALM) return
        val dx = ((lastX - (l + 11 * u)) / (30 * px)).roundToInt().coerceIn(-1, 1)
        val dy = ((lastY - (t + 9 * u)) / (30 * px)).roundToInt().coerceIn(-1, 1)
        fun box(x: Int, yy: Int, w: Int, h: Int, c: Int) {
            paint.color = c; paint.alpha = (alpha * 255).toInt()
            canvas.drawRect(l + x * u, t + yy * u, l + (x + w) * u, t + (yy + h) * u, paint)
        }
        for (ex in intArrayOf(9, 14)) { box(ex, 9, 1, 1, 0xFFFFD9AE.toInt()); box(ex + dx, 8 + dy, 2, 2, 0xFF1C0E30.toInt()) }
    }

    private val soon: Bitmap by lazy {
        Bitmap.createBitmap(180, 80, Bitmap.Config.ARGB_8888).also { b ->
            val p = Paint().apply {
                isAntiAlias = false; textAlign = Paint.Align.CENTER; textSize = 52f
                typeface = res.getFont(R.font.readex); fontVariationSettings = "'wght' 700"
            }
            val c = Canvas(b)
            p.color = 0xFF2A1B3D.toInt(); c.drawText("قريبًا", 92f, 58f, p)
            p.color = 0xFFFFE6B0.toInt(); c.drawText("قريبًا", 90f, 55f, p)
        }
    }

    private class Lamp(val x: Float, val y: Float, val color: Int, val power: Float, val reach: Float)
    private val lamps = arrayOf(
        arrayOf(Lamp(30f, 101f, 0xFFD696, .55f, 90f), Lamp(150f, 101f, 0xFFD696, .55f, 90f)),
        arrayOf(Lamp(140f, 70f, 0xFFE8B4, .85f, 200f)),
        arrayOf(Lamp(145f, 165f, 0xFFC4A0, .8f, 110f)),
        arrayOf(Lamp(90f, 75f, 0xE6E0D0, .7f, 180f)))
    private val litColor = IntArray(S * S)

    private fun solid(x: Int, y: Int) = x in 0 until S && y in 0 until S && grid[y * S + x] ushr 24 == 255

    /** النور بينعكس على الشخصية: لمعة على الحرف المواجه للمصدر وظل خفيف على الناحية التانية. */
    private fun reflect(n: Int, px: Float, sceneLeft: Float) {
        val k = cell / px
        for (i in grid.indices) {
            val c = grid[i]; litColor[i] = c
            if (c ushr 24 != 255) continue
            val gx = i % S; val gy = i / S
            val sx = (left + gx * cell - sceneLeft) / px; val sy = 262f - (63 - gy) * k
            var r = Color.red(c).toFloat(); var g = Color.green(c).toFloat(); var b = Color.blue(c).toFloat()
            for (l in lamps[n]) {
                val dx = l.x - sx; val dy = l.y - sy
                val d = hypot(dx, dy).coerceAtLeast(1f)
                val fall = l.power / (1 + (d / l.reach).pow(2))
                val ox = if (abs(dx / d) > .38f) sign(dx).toInt() else 0
                val oy = if (abs(dy / d) > .38f) sign(dy).toInt() else 0
                // بيكسلين لقدّام علشان الإطار الغامق ما ياكلش اللمعة
                val near = !solid(gx + ox, gy + oy) || !solid(gx + 2 * ox, gy + 2 * oy)
                val far = !near && (!solid(gx - ox, gy - oy) || !solid(gx - 2 * ox, gy - 2 * oy))
                val a = fall * (if (near) .5f else .12f)
                r += (Color.red(l.color) - r) * a; g += (Color.green(l.color) - g) * a; b += (Color.blue(l.color) - b) * a
                if (far) { val dim = 1 - .25f * fall; r *= dim; g *= dim; b *= dim }
            }
            litColor[i] = Color.rgb(r.toInt(), g.toInt(), b.toInt())
        }
    }

    /** رقم النسخة المتثبتة، بيتكتب على الرمل. */
    var version = ""
    private var beachAt = 0L
    var hideJin = false
    val jinRect = RectF()
    private val density = res.displayMetrics.density
    private fun snap(v: Float) = round(v * density) / density
    /** بيكسل المشهد = عدد صحيح من بيكسلات الشاشة، علشان المربعات تطلع متساوية. */
    private fun scenePx(w: Float, ground: Float) = ceil(max(w / 180f, ground / 262f) * density - .02f) / density

    private val glyphs = mapOf(
        'B' to "11110 10001 10001 11110 10001 10001 11110", 'Y' to "10001 10001 01010 00100 00100 00100 00100",
        'H' to "10001 10001 10001 11111 10001 10001 10001", 'I' to "11111 00100 00100 00100 00100 00100 11111",
        'M' to "10001 11011 10101 10101 10001 10001 10001", 'V' to "10001 10001 10001 10001 01010 01010 00100",
        '.' to "00000 00000 00000 00000 00000 01100 01100", '0' to "01110 10001 10011 10101 11001 10001 01110",
        '1' to "00100 01100 00100 00100 00100 00100 01110", '2' to "01110 10001 00001 00010 00100 01000 11111",
        '3' to "11110 00001 00001 01110 00001 00001 11110", '4' to "00010 00110 01010 10010 11111 00010 00010",
        '5' to "11111 10000 11110 00001 00001 10001 01110", '6' to "00110 01000 10000 11110 10001 10001 01110",
        '7' to "11111 00001 00010 00100 01000 01000 01000", '8' to "01110 10001 10001 01110 10001 10001 01110",
        '9' to "01110 10001 10001 01111 00001 00010 01100").mapValues { it.value.replace(" ", "") }

    /** نفس حركة الموجة اللي في الرسمة: الكتابة بتظهر من ورا المية وهي راجعة. */
    private fun waveFront(f: Int): Float {
        val idle = 208f + 3f * sin(f * PI.toFloat() / 12)
        if (f !in 48..68) return idle
        val t = (f - 48) / 20f
        return 260f + (idle - 260f) * (t * t * (3 - 2 * t))
    }

    private fun sandText(canvas: Canvas, f: Int, px: Float, alpha: Float) {
        val number = version.takeWhile { it.isDigit() || it == '.' }
        canvas.save()
        canvas.clipRect(dst.left, dst.top + (waveFront(f) + 3) * px, dst.right, dst.bottom)
        fun line(text: String, y: Int) {
            // الرقم الطويل بيصغّر علشان يفضل جنب JIN
            val unit = if (text.length * 12 <= 90) 2 else 1
            val start = 116 - (text.length * 6 - 1) * unit / 2
            for (pass in 0..1) {
                paint.color = if (pass == 0) 0xFFF0D29C.toInt() else 0xFF5A3A1E.toInt()
                paint.alpha = (alpha * 255).toInt()
                val drop = if (pass == 0) 1 else 0
                text.forEachIndexed { k, ch ->
                    glyphs[ch]?.forEachIndexed { j, bit ->
                        if (bit == '1') {
                            val x = dst.left + (start + (k * 6 + j % 5) * unit) * px
                            val v = dst.top + (y + j / 5 * unit + drop) * px
                            canvas.drawRect(x, v, x + unit * px, v + unit * px, paint)
                        }
                    }
                }
            }
        }
        line("BY HIM", 226)
        if (number.isNotEmpty()) line("V$number", 244)
        canvas.restore()
    }

    /** بيتنده لما التليفون المفروض يهتز. */
    var onBuzz: (() -> Unit)? = null
    private var lastFrame = -1

    fun scatter(force: Float) { jumpAt = android.os.SystemClock.uptimeMillis() }

    private fun sheet(n: Int) = sheets.getOrPut(n) {
        val id = intArrayOf(R.drawable.intro_0, R.drawable.intro_1, R.drawable.intro_2,
            R.drawable.intro_3)[n.coerceIn(0, 3)]
        BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false })
    }

    private fun boundsOf(n: Int) = bounds.getOrPut(n) {
        val r = Rect()
        for (f in 0 until sheet(n).width / S) {
            sheet(n).getPixels(grid, 0, S, f * S, 0, S, S)
            for (i in grid.indices) if (grid[i] ushr 24 != 0) r.union(i % S, i / S, i % S + 1, i / S + 1)
        }
        r
    }

    /** يتقدّم ٥ ثواني، يقف ٣، ويرجع بالعكس. */
    private fun progress(seconds: Float): Float {
        val s = max(0f, seconds) % 11f
        return when { s < 6.4f -> s / 6.4f; s < 8.5f -> 1f; else -> (11f - s) / 2.5f }
    }

    /** المكتبة: القصة بتتعرض مرة واحدة لقدّام، وبعدها لوب القراءة. */
    private class Part(val from: Int, val to: Int, val seconds: Float)

    /** قصة كل صفحة: من فريم لفريم في مدة محددة. الصفحتين الأولانيين كل الفريمات في ٧ ثواني. */
    private fun board(n: Int): List<Part> = when (n) {
        // المحادثة: يكلمه ويرد، وبعدين ما يردش، "هسأل Claude أحسن"، السكينة والخضّة، وخلاص
        2 -> listOf(Part(0, 100, 5.5f), Part(100, 128, 2.5f), Part(128, 144, 1.5f))
        // المستوى: النتيجة على القمر، ينزعج، مذاكرة والشمس والقمر بيلفوا، ١٠٠٪، ينام ويحلم إنه بيضرب JIN
        3 -> listOf(Part(36, 48, .7f), Part(48, 72, 1.8f), Part(72, 150, 2.1f), Part(150, 168, .8f),
            Part(168, 192, .9f), Part(192, 228, 2.7f))
        else -> listOf(Part(0, sheet(n).width / S, 7f))
    }

    private fun libraryFrame(n: Int, seconds: Float, count: Int): Int {
        var t = max(0f, seconds)
        val parts = board(n)
        for (p in parts) {
            if (t < p.seconds) return (p.from + (t / p.seconds * (p.to - p.from)).toInt()).coerceAtMost(min(p.to, count) - 1)
            t -= p.seconds
        }
        val end = min(parts.last().to, count)
        val loop = if (n == 2) 8 else 18
        return end - loop + (t * 9f).toInt() % loop
    }

    private fun ease(v: Float) = v.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    private val airX = FloatArray(40); private val airY = FloatArray(40)
    private val airVX = FloatArray(40); private val airVY = FloatArray(40)

    /** تلج، ورق ورد، سحاب، فراشات ليل، وورق شجر: بتتحرك مع اتجاه الصباع وتهرب منه. */
    private fun weather(canvas: Canvas, n: Int, time: Long, step: Float, w: Float, h: Float, shown: Float,
                        finger: PointF?, moving: Boolean) {
        val clock = if (moving) (time % 600_000) / 1000f else 0f
        val dt = step.coerceAtMost(2f)
        for (k in 0 until 34) {
            val seed = k * .61803f % 1f
            val fall = when (n) { 0 -> -6f - seed * 8; 1 -> 18f + seed * 20; 3 -> 20f + seed * 18; 4 -> -20f - seed * 26; else -> 2f + seed * 4 }
            val drift = when (n) { 1 -> 12f; 3 -> 16f; else -> 0f }
            var x = (seed * 7.31f * w + clock * drift + sin(clock + k) * 9) % w
            var y = (k * 53f % h + clock * fall) % h
            if (y < 0f) y += h
            x += airX[k]; y += airY[k]
            if (finger != null) {
                val dx = x - finger.x; val dy = y - finger.y
                val d = hypot(dx, dy)
                if (d < 80f && d > .1f) { val f = (1 - d / 80f) * 1.8f * dt; airVX[k] += dx / d * f; airVY[k] += dy / d * f }
            }
            airVX[k] = (airVX[k] + wind * .35f * dt - airX[k] * .012f * dt) * .9f
            airVY[k] = (airVY[k] - airY[k] * .012f * dt) * .9f
            airX[k] += airVX[k] * dt; airY[k] += airVY[k] * dt
            paint.color = when (n) {
                0 -> 0xFFFFE2A8.toInt()
                1 -> if (k % 2 == 0) 0xFFFFB7CE.toInt() else 0xFFFF8FB3.toInt()
                2 -> if (k % 4 == 0) 0xFFFFE27A.toInt() else Color.WHITE
                3 -> if (k % 2 == 0) 0xFFFFB067.toInt() else 0xFFE8663D.toInt()
                else -> 0xFFE4FBFF.toInt()
            }
            val glow = if (n == 0 || n == 2) .25f + .65f * abs(sin(clock * 2 + k)) else .85f
            paint.alpha = (shown * glow * 255).toInt()
            if (n == 1 || n == 3) {
                val flip = if (sin(clock * 4 + k) > 0) 6f else 0f
                canvas.drawRect(x, y, x + 6, y + 4, paint)
                canvas.drawRect(x + flip - 2, y + 4, x + flip + 3, y + 7, paint)
            } else {
                val size = if (n == 4) 4f + k % 3 * 2 else 3f + k % 2
                canvas.drawRect(x, y, x + size, y + size, paint)
            }
        }
    }

    /** خط الأرض بالـ dp، علشان التدرج اللي تحت يبدأ منه. */
    var floorY = 0f
        private set
    private var lastSeconds = 60f
    private var from: IntArray? = null; private var to: IntArray? = null
    private var cols = 0; private var rows = 0; private var block = 1f

    /** صورة الصفحة كلها مربعات: كل مربع بيكسل واحد. */
    private fun snapshot(n: Int, time: Long, w: Float, seconds: Float): IntArray {
        val bmp = Bitmap.createBitmap(cols, rows, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.scale(1 / block, 1 / block)
        pageSky(c, n.coerceIn(0, 5), time, w, floorY, 1f, seconds)
        if (n < 4) for (i in grid.indices) {
            val color = litColor[i]
            if (color ushr 24 == 0) continue
            paint.color = color
            val x = left + (i % S) * cell; val y = top + (i / S) * cell
            c.drawRect(x, y, x + cell, y + cell, paint)
        }
        return IntArray(cols * rows).also { bmp.getPixels(it, 0, cols, 0, 0, cols, rows); bmp.recycle() }
    }

    /** موجة بيكسلات مايلة: القديم يصغر، مربع بلون الصفحة ينوّر، والجديد يكبر مكانه. */
    private fun scatterPixels(canvas: Canvas, a: IntArray, b: IntArray, t: Float, shown: Float, tint: Int) {
        for (i in a.indices) {
            val col = i % cols; val row = i / cols
            val across = (if (forward) col else cols - 1 - col) / cols.toFloat()
            val start = across * .4f + row / rows.toFloat() * .2f + (i * 37 % 101) / 101f * .06f
            val e = ((t - start) / .32f).coerceIn(0f, 1f)
            val fresh = e >= .5f
            val size = block * ease(abs(e - .5f) * 2).coerceAtLeast(.25f)
            val c = if (e > .3f && e < .7f) tint else if (fresh) b[i] else a[i]
            if (c ushr 24 == 0) continue
            val pad = (block - size) / 2
            val x = col * block + pad; val y = row * block + pad
            paint.color = c; paint.alpha = (shown * (c ushr 24)).toInt()
            canvas.drawRect(x, y, x + size, y + size, paint)
        }
    }

    fun draw(canvas: Canvas, n: Int, color: Int, time: Long, step: Float, cx: Float, cy: Float, width: Float, height: Float,
             since: Float, shown: Float, finger: PointF?) {
        if (shown <= 0f) return
        val moving = android.animation.ValueAnimator.areAnimatorsEnabled()
        if (born == 0L) born = time
        if (n != page) {
            lastFrame = -1
            from = null; to = null
            // الصورة القديمة بتتاخد قبل ما المقاسات تتغير
            arrived = time; forward = n > page
            burst = false; fallAt = -10000L; noteAt = -10000L; combo = 0; lookUntil = 0L; holdFrom = 0L
            if (page >= 0 && moving && cols > 0) { from = snapshot(page, time, cx * 2, lastSeconds); changed = time }
            starAt = -10000L
            paused = 0L; slapAt = -10000L; mood = Mood.CALM; moodUntil = 0L; pressAt = 0L
            if (n == 4) beachAt = time + if (from != null) TRANSITION else 0L
            page = n
        }
        // مفيش لمس غير بعد ثانية من تغيير الصفحة، ولمسة بدأت قبلها بتتلغي لحد ما يرفع صباعه
        if (finger == null) blocked = false else if (time - arrived < TOUCH_DELAY) blocked = true
        @Suppress("NAME_SHADOWING") val finger = finger?.takeIf { !blocked }
        hold = finger
        val delta = if (frameAt == 0L) 0L else (time - frameAt).coerceIn(0L, 50L)
        frameAt = time
        gesture(time, finger)
        if (n == 2 && mood == Mood.DIZZY && time - slapAt > 2100) { slapAt = time; slapHit = false }
        val slapping = n == 2 && time - slapAt < 1900
        busy = slapping || time - fallAt < dur || (if (n >= 4) mood != Mood.CALM else time < lookUntil || finger != null)
        // القصة مكمّلة وانت لامس الشاشة، علشان المشهد يفضل حي
        lastEyeX = cx
        wind += ((if (finger != null) (finger.x - cx) / width * 2f else 0f) - wind) * .08f
        val r = boundsOf(n.coerceAtMost(3))
        // أكبر مقاس، والأرض ثابتة فوق النصوص بمسافة
        // الأرض ومقاس البيكسل ثابتين في كل الصفحات، علشان الرسمة متطلعش وتنزل
        val unit = scenePx(cx * 2, snap(cy + height / 2))
        val floor = snap(cy + height / 2 - unit * 2)
        cell = if (50 * unit * 2 <= height) unit * 2 else unit
        left = snap(cx - cell * r.exactCenterX())
        top = floor - 63 * cell
        floorY = top + 63 * cell
        lastSeconds = when {
            !moving -> 60f
            n < 4 -> libraryFrame(n, since - paused / 1000f, sheet(n).width / S) / 9f
            else -> since
        }
        val px = scenePx(cx * 2, floorY)
        val t = (time - changed) / TRANSITION.toFloat()
        val changing = from != null && t < 1f
        // الصفحة الجديدة بتظهر في آخر الانتقال علشان مفيش قفزة
        val real = if (changing) shown * ((t - .8f) / .2f).coerceIn(0f, 1f) else shown
        if (!changing) {
            from = null; to = null
            block = 5 * px
            cols = ceil(cx * 2 / block).toInt(); rows = ceil((floorY + 58 * px) / block).toInt()
            pageSky(canvas, n.coerceIn(0, 5), time, cx * 2, floorY, shown, lastSeconds)
        }
        // اهتزازة لما علامة التعجب تظهر على الشط
        if (n == 4 && moving) {
            val frame = ((time - beachAt) * 120 / 7000).toInt()
            if (lastFrame in 0..71 && frame >= 72) onBuzz?.invoke()
            lastFrame = frame.coerceAtLeast(0)
        }
        if (n >= 4) grid.fill(0) // الشط مرسوم كامل، مفيش شخصية فوقيه
        if (touching && finger == null) starAt = time
        if (touching && finger == null) waveUntil = time + 1400
        touching = finger != null
        if (finger != null) {
            lookUntil = time + 900
            // يبص على اتجاه الصباع: شمال، يمين، فوق، تحت
            val dx = finger.x - cx; val dy = finger.y - cy
            side = if (abs(dx) > abs(dy)) (if (dx < 0) 1 else 2) else (if (dy < 0) 3 else 4)
        }
        if (n < 4) {
        val count = sheet(n).width / S
        val falling = time - fallAt < dur
        if (finger == null) holdFrom = 0L else if (holdFrom == 0L) holdFrom = time
        // يقف ويبص: القصة بتقف مكانها وتكمل من نفس الفريم
        if ((finger != null || falling) && !asleep() && !slapping) paused += delta
        val frame = if (!moving) count - 1 else libraryFrame(n, since - paused / 1000f, count)
        if (moving && frame != lastFrame) {
            val cues = when (n) { 0 -> intArrayOf(50, 60); 1 -> intArrayOf(24, 69); 2 -> intArrayOf(128, 144); else -> intArrayOf(48, 152) }
            if (cues.any { lastFrame < it && frame >= it && lastFrame >= 0 }) onBuzz?.invoke()
        }
        lastFrame = frame
        if (slapping) slap(time, finger)
        else {
            sheet(n).getPixels(grid, 0, S, frame * S, 0, S, S)
            if (time < lookUntil && !asleep() && moving) lookAtFinger(n, frame)
        }
        // البيكسلات اللي تتحرك هي الشخصية بس: المكتبة والدكة ثابتين
        body.fill(false); back.fill(0)
        if (!slapping && !asleep()) {
            val first = sheet(n)
            val two = n == 2
            val who = if (finger != null) (if (two && finger.x > lastEyeX) 1 else 0) else fallWho
            for (y in 0 until S) {
                val bench = if (n == 1) first.getPixel(16, y) else 0
                for (x in 0 until S) {
                    val i = y * S + x
                    val mine = when (n) { 0 -> x < 40; 1 -> x in 19..46; 2 -> y >= 19 && (if (who == 0) x < 30 else x >= 34); else -> true }
                    if (n == 1 && x in 19..46) back[i] = bench
                    body[i] = mine && grid[i] != bench
                }
            }
        }
        reflect(n, px, snap(cx - 90 * px))
        }
        if (changing) {
            val old = from!!
            canvas.drawColor(0xFF0E0A18.toInt())
            val next = to ?: snapshot(n, time, cx * 2, 0f).also { to = it }
            scatterPixels(canvas, old, next, t, shown, color)
            if (real <= 0f) return
            pageSky(canvas, n.coerceIn(0, 5), time, cx * 2, floorY, real, lastSeconds)
        }
        if (n >= 4) {
            if (time - noteAt < 1200) emote(canvas, note, tapX, floorY - 110 * px, 5 * px, shown)
            return
        }

        val enter = if (moving) ease((time - born) / 900f) else 1f
        val float = if (!moving) 0f else 0f -
            (1 - enter) * cell * 26
        val dt = step.coerceAtMost(2f)
        val t0 = (time - fallAt).toFloat()
        val center = left + cell * (when { n == 2 -> if (fallWho == 0) 16f else 48f; n == 0 -> 22f; else -> 32f })
        val playing = t0 < dur && n in 0..3
        if (playing) pose(scripts[n][combo - 1], t0) else { pose.fill(0f); pose[3] = 1f; pose[4] = 1f; pose[6] = -1f }
        val away = if (tapX < center) 1f else -1f
        val hop = pose[2] * cell
        val disturbed = finger != null || playing || ox.any { abs(it) > .5f }
        if (disturbed) for (i in grid.indices) if (back[i] ushr 24 != 0) {
            paint.color = back[i]; paint.alpha = (real * 255).toInt()
            val rx = left + (i % S) * cell; val ry = top + (i / S) * cell + float
            canvas.drawRect(rx, ry, rx + cell, ry + cell, paint)
        }
        val radius = cell * 7
        // الثابت الأول، وبعدين الشخصية بتحويلة واحدة فوقه
        for (pass in 0..1) {
        canvas.save()
        if (pass == 1 && playing) {
            canvas.translate(pose[1] * away * cell, -hop)
            canvas.rotate(pose[5] * away, center, floorY)
            canvas.scale(pose[3], pose[4], center, floorY)
        }
        for (i in grid.indices) {
            var rx = left + (i % S) * cell; var ry = top + (i / S) * cell + float
            if (pass == 0 && body[i]) {
                // تهرب من الصباع وترجع بزنبرك
                if (finger != null) {
                    val dx = rx + ox[i] - finger.x; val dy = ry + oy[i] - finger.y
                    val d = hypot(dx, dy)
                    if (d < radius && d > .1f) { val f = (1 - d / radius) * 2f * dt; vx[i] += dx / d * f; vy[i] += dy / d * f }
                }
                if (burst) {
                    val dx = rx - tapX; val dy = ry - lastY
                    val d = hypot(dx, dy).coerceAtLeast(1f)
                    val f = cell * 2.2f * (1 - d / (cell * 40)).coerceAtLeast(0f)
                    vx[i] += dx / d * f; vy[i] += dy / d * f
                }
            }
            if (pass == 0) {
            vx[i] = (vx[i] - ox[i] * .1f * dt) * .8f; vy[i] = (vy[i] - oy[i] * .1f * dt) * .8f
            ox[i] += vx[i] * dt; oy[i] += vy[i] * dt
            }
            val c = litColor[i]
            if (c ushr 24 == 0) continue
            rx += ox[i]; ry += oy[i]
            paint.color = c; paint.alpha = (real * (c ushr 24)).toInt()
            if (body[i] != (pass == 1)) continue
            canvas.drawRect(rx, ry, rx + cell, ry + cell, paint)
        }
        canvas.restore()
        }
        burst = false
        val held = if (holdFrom == 0L) 0L else time - holdFrom
        val mark = when {
            asleep() -> if (finger != null || time - noteAt < 1200) 5 else -1
            pose[6] >= 0f -> pose[6].toInt()
            held > 2000 -> 0
            held > 250 -> 2
            time - noteAt < 1000 && note == 2 -> 2
            else -> -1
        }
        // العلامة بتطلع بنطة صغيرة مش مرة واحدة
        if (mark != lastMark) { lastMark = mark; markAt = time }
        val m = ((time - markAt) / 220f).coerceIn(0f, 1f)
        val pop = m + sin(m * PI.toFloat()) * .35f
        if (mark >= 0) emote(canvas, mark, center, floorY - cell * (if (asleep()) 22 else 40) - hop, cell * 1.6f * pop, real)
    }

    /** كل صفحة ليها نفس المدة. */
    fun duration(n: Int) = board(n.coerceIn(0, 3)).sumOf { it.seconds.toDouble() }.toFloat()

    companion object { const val TRANSITION = 900L }
}

/** خلفية كل صفحة حسب لونها: تلج، ورد وقت الغروب، صبح، ليل، ورق أخضر. */
object PixelBack {
    fun make(res: Resources, w: Float, h: Float, color: Int): Bitmap {
        val hue = FloatArray(3).also { Color.colorToHSV(color, it) }[0]
        val id = when {
            hue > 290f -> R.drawable.bg_1
            hue < 22f -> R.drawable.bg_3
            hue < 70f -> R.drawable.bg_0
            hue < 215f -> R.drawable.bg_4
            else -> R.drawable.bg_2
        }
        return BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false })
    }
}
