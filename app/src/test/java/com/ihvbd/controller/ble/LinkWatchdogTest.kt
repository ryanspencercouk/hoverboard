package com.ihvbd.controller.ble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkWatchdogTest {
    @Test
    fun dropsOnlyAfterEightSecondsOfSilence() {
        assertEquals(8_000L, LinkWatchdog.NOTIFICATION_TIMEOUT_MS)
        assertFalse(LinkWatchdog.shouldDrop(receivedAnyNotify = false, lastRxAtMs = 0L, nowMs = 20_000L))
        assertFalse(LinkWatchdog.shouldDrop(receivedAnyNotify = true, lastRxAtMs = 1_000L, nowMs = 4_000L))
        assertFalse(LinkWatchdog.shouldDrop(receivedAnyNotify = true, lastRxAtMs = 1_000L, nowMs = 9_000L))
        assertTrue(LinkWatchdog.shouldDrop(receivedAnyNotify = true, lastRxAtMs = 1_000L, nowMs = 9_001L))
        assertEquals("No notifications for 8s, dropping link", LinkWatchdog.dropReason())
    }
}
