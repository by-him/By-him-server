package com.byhim.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory

/** Blocking: call off the main thread. */
object Images {
    private const val MAX_BYTES = 8 * 1024 * 1024

    fun load(url: String, timeoutMs: Int): Bitmap? = runCatching {
        val link = java.net.URL(url).openConnection().apply { connectTimeout = timeoutMs; readTimeout = timeoutMs }
        val bytes = link.getInputStream().use { Downloads.readAtMost(it, MAX_BYTES) }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        o.inSampleSize = Downloads.sampleSize(o.outWidth, o.outHeight, 1200)
        o.inJustDecodeBounds = false
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    }.getOrNull()
}
