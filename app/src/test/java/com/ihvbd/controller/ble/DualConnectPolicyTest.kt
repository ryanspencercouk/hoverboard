package com.ihvbd.controller.ble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DualConnectPolicyTest {
    @Test
    fun disconnectedSessionsDoNotBlockSecondBoard() {
        val states = listOf(LinkState.CONNECTED, LinkState.DISCONNECTED)
        assertEquals(1, DualConnectPolicy.activeCount(states))
        assertTrue(DualConnectPolicy.activeCount(states) < DualConnectPolicy.MAX_SESSIONS)
        assertFalse(DualConnectPolicy.countsTowardLimit(LinkState.DISCONNECTED))
        assertTrue(DualConnectPolicy.countsTowardLimit(LinkState.CONNECTING))
    }

    @Test
    fun duplicateConnectIsIgnoredWhileHandshakeIsRunning() {
        assertTrue(DualConnectPolicy.shouldIgnoreDuplicateConnect(LinkState.CONNECTING))
        assertTrue(DualConnectPolicy.shouldIgnoreDuplicateConnect(LinkState.AUTHENTICATING))
        assertTrue(DualConnectPolicy.shouldIgnoreDuplicateConnect(LinkState.RECONNECTING))
        assertTrue(DualConnectPolicy.shouldIgnoreDuplicateConnect(LinkState.CONNECTED))
        assertFalse(DualConnectPolicy.shouldIgnoreDuplicateConnect(LinkState.DISCONNECTED))
        assertTrue(DualConnectPolicy.canStartConnect(null))
        assertTrue(DualConnectPolicy.canStartConnect(LinkState.DISCONNECTED))
    }

    @Test
    fun autoReconnectConnectDoesNotCancelReconnectJob() {
        assertFalse(DualConnectPolicy.shouldCancelReconnectJob(fromAutoReconnect = true))
        assertTrue(DualConnectPolicy.shouldCancelReconnectJob(fromAutoReconnect = false))
        assertEquals(400L, DualConnectPolicy.CONNECT_GAP_MS)
    }
}
