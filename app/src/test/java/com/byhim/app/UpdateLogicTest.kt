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
}
