package com.byhim.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateLogicTest {
    @Test fun olderThanMinimumIsForced() = assertTrue(UpdateLogic.isForced(100, 101))
    @Test fun minimumOrNewerIsNotForced() {
        assertFalse(UpdateLogic.isForced(101, 101))
        assertFalse(UpdateLogic.isForced(102, 101))
        assertFalse(UpdateLogic.isForced(1, 0))
    }
    @Test fun tagKeepsItsColour() {
        assertTrue(parseTag("عرض #fff") == ("عرض" to "#ffffff"))
        assertTrue(parseTag("عرض#ff9500") == ("عرض" to "#ff9500"))
        assertTrue(parseTag(" اصلاح ") == ("إصلاح" to null))
    }
    @Test fun cardsFlowLikeFlex() {
        val short = "a" to "b"
        val medium = "a" to "b".repeat(50)
        val long = "a" to "b".repeat(90)
        assertTrue(flexRows(listOf(short, long, short)).map { row -> row.map { it.index } } == listOf(listOf(0, 2), listOf(1)))
        assertTrue(flexRows(listOf(medium, short)).single().map { it.grow } == listOf(1.35f, 1f))
        assertTrue(flexRows(listOf(medium, medium)).size == 2)
    }
}
