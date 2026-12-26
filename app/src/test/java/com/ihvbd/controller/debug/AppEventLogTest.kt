package com.ihvbd.controller.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AppEventLogTest {
    @Before
    fun reset() {
        AppEventLog.clear()
    }

    @Test
    fun keepsAtLeastTwoThousandEntriesAndRedactsSecrets() {
        repeat(AppEventLog.LIMIT + 25) { index ->
            AppEventLog.add("ble", "entry $index CODE=000000", timestampMs = index.toLong())
        }
        val snapshot = AppEventLog.snapshot()
        assertEquals(AppEventLog.LIMIT, snapshot.size)
        assertTrue(AppEventLog.LIMIT >= 2_000)
        assertEquals(25L, snapshot.first().timestampMs)
        assertTrue(snapshot.last().message.contains("CODE=******"))
        assertFalse(snapshot.any { it.message.contains("CODE=000000") })
    }
}
