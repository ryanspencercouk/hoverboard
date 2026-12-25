package com.ihvbd.controller.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MutualAuthenticationTest {
    @Test
    fun handshakeFollowsStockSequence() {
        val auth = MutualAuthentication(randomByte = { 10 })
        assertEquals("+VER?", auth.startCommand())

        val afterVer = auth.onNotification("+VER=1.0.0")
        assertEquals(listOf("+PM?"), afterVer)

        val nonce = "0123456789AB"
        val hash = BleEncryption.encryptionStringOfValue(nonce)
        val afterNonce = auth.onNotification("+PM>$nonce")
        assertEquals(listOf("+PM<$hash"), afterNonce)

        val afterOk = auth.onNotification("+PM=OK")
        assertEquals(1, afterOk.size)
        assertTrue(afterOk[0].startsWith("+PA<"))
        val code = afterOk[0].removePrefix("+PA<")
        assertEquals("101010101010", code)
        assertTrue(auth.trusted)
        assertFalse(auth.credible)

        val expected = BleEncryption.hashChallengePayload(code).uppercase()
        auth.onNotification("+PA>$expected")
        assertTrue(auth.credible)
        assertTrue(auth.isComplete)
    }

    @Test
    fun rejectedPmDoesNotTrust() {
        val auth = MutualAuthentication()
        auth.onNotification("+VER=board")
        auth.onNotification("+PM=NK")
        assertFalse(auth.trusted)
        assertFalse(auth.isComplete)
    }

    @Test
    fun scanMatcherAcceptsReversedUuidBytes() {
        val reversed = Commands.hexFrame(HoverUuids.SERVICE_UUID_REVERSED_HEX)
        assertTrue(ScanMatcher.matchesAdvertisement(emptyList(), reversed, showAll = false))
        assertTrue(
            ScanMatcher.matchesAdvertisement(
                listOf(HoverUuids.SERVICE.toString()),
                null,
                showAll = false,
            ),
        )
        assertFalse(ScanMatcher.matchesAdvertisement(emptyList(), byteArrayOf(0x01, 0x02), showAll = false))
        assertTrue(ScanMatcher.matchesAdvertisement(emptyList(), byteArrayOf(0x01, 0x02), showAll = true))
    }
}
