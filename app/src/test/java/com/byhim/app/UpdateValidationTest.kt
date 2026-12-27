package com.byhim.app

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class UpdateValidationTest {
    private val sha = "a".repeat(64)
    private fun ok(code: Int? = 26, name: String = "0.26", url: String = "https://github.com/a.apk",
                   hash: String = sha, min: Int? = 0) = UpdateLogic.isValid(code, name, url, hash, min)

    @Test fun acceptsReleasePipelineValues() {
        assertTrue(ok())
        assertTrue(ok(code = 10500, name = "1.05", min = 10500))
    }
    @Test fun rejectsImpossibleVersions() {
        assertFalse(ok(code = null)); assertFalse(ok(code = 0))
        assertFalse(ok(min = -1)); assertFalse(ok(min = 27)); assertFalse(ok(min = null))
    }
    @Test fun rejectsUnsafeFields() {
        assertFalse(ok(name = "")); assertFalse(ok(name = "../x"))
        assertFalse(ok(url = "http://github.com/a.apk")); assertFalse(ok(url = "https://"))
        assertFalse(ok(url = "https://user@evil.example/a.apk"))
        assertFalse(ok(hash = "abc"))
    }
    @Test fun onlyWholeIntsAreVersionNumbers() {
        assertEquals(5, UpdateLogic.wholeNumber(5L))
        assertNull(UpdateLogic.wholeNumber("5")); assertNull(UpdateLogic.wholeNumber(5.5))
        assertNull(UpdateLogic.wholeNumber(4294967297L))
    }
    @Test fun readStopsAtLimit() {
        assertEquals(10, Downloads.readAtMost(ByteArrayInputStream(ByteArray(10)), 10).size)
        assertThrows(IOException::class.java) { Downloads.readAtMost(ByteArrayInputStream(ByteArray(11)), 10) }
    }
    @Test fun sampleSizeBoundsBothSides() {
        assertEquals(1, Downloads.sampleSize(900, 600, 1200))
        assertEquals(32, Downloads.sampleSize(900, 40000, 1200))
    }
}
