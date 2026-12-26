package com.byhim.app

import android.graphics.*

/** Real blur of whatever is drawn behind the capsule, rebuilt every frame. All units dp. */
class Glass {
    private var bmp: Bitmap? = null
    private var a = IntArray(0)
    private var b = IntArray(0)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    fun draw(c: Canvas, r: RectF, alpha: Float, behind: (Canvas) -> Unit) {
        val pad = 18f; val k = 1f / 3
        val bw = ((r.width() + pad * 2) * k).toInt(); val bh = ((r.height() + pad * 2) * k).toInt()
        val m = bmp?.takeIf { it.width == bw && it.height == bh }
            ?: Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888).also { bmp = it; a = IntArray(bw * bh); b = IntArray(bw * bh) }
        m.eraseColor(Color.BLACK)
        val mc = Canvas(m)
        mc.scale(k, k); mc.translate(pad - r.left, pad - r.top)
        behind(mc)
        m.getPixels(a, 0, bw, 0, 0, bw, bh)
        repeat(3) { pass(a, b, bw, bh, 1, bw); pass(b, a, bh, bw, bw, 1) }
        m.setPixels(a, 0, bw, 0, 0, bw, bh)
        paint.shader = BitmapShader(m, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(1 / k, 1 / k); postTranslate(r.left - pad, r.top - pad) })
        }
        val round = r.height() / 2
        paint.style = Paint.Style.FILL; paint.alpha = (alpha * 255).toInt()
        c.drawRoundRect(r, round, round, paint)
        paint.shader = null
        paint.color = Color.argb((18 * alpha).toInt(), 255, 255, 255)
        c.drawRoundRect(r, round, round, paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = .8f
        paint.color = Color.argb((80 * alpha).toInt(), 255, 255, 255)
        c.drawRoundRect(r, round, round, paint)
    }

    /** One box-blur pass along lines of length n. */
    private fun pass(src: IntArray, dst: IntArray, n: Int, lines: Int, step: Int, jump: Int) {
        val rad = 2
        for (l in 0 until lines) for (i in 0 until n) {
            var red = 0; var green = 0; var blue = 0
            for (j in -rad..rad) {
                val p = src[l * jump + (i + j).coerceIn(0, n - 1) * step]
                red += p shr 16 and 255; green += p shr 8 and 255; blue += p and 255
            }
            dst[l * jump + i * step] = Color.rgb(red / 5, green / 5, blue / 5)
        }
    }
}
