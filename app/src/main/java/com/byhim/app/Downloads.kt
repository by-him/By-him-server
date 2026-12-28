package com.byhim.app

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** Size limits for everything read from the network into memory. No Android here, so it is unit tested. */
object Downloads {
    fun readAtMost(input: InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return out.toByteArray()
            if (out.size() + count > limit) throw IOException("response larger than $limit bytes")
            out.write(buffer, 0, count)
        }
    }

    /** Power of two that brings both sides to about maxSide or less (under twice it). */
    fun sampleSize(width: Int, height: Int, maxSide: Int): Int {
        var sample = 1
        while (maxOf(width, height) / sample >= maxSide * 2) sample *= 2
        return sample
    }
}
