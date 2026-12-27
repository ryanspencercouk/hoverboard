package com.ihvbd.controller.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinSecurityTest {
    @Test
    fun saltedHashVerifiesAndRejectsWrongPin() {
        val stored = PinHasher.hash("2468")
        assertTrue(PinHasher.isSaltedHash(stored))
        assertTrue(PinHasher.matches("2468", stored))
        assertFalse(PinHasher.matches("0000", stored))
        assertTrue(stored != PinHasher.hash("2468"))
        assertFalse(PinHasher.isSaltedHash("legacy-keystore-blob"))
    }

    @Test
    fun throttleLocksAfterFiveFailuresAndEscalates() {
        val throttle = PinThrottle()
        repeat(4) { throttle.recordFailure(1_000L) }
        assertFalse(throttle.isLocked(1_000L))
        val firstLock = throttle.recordFailure(1_000L)
        assertEquals(30_000L, firstLock)
        assertTrue(throttle.isLocked(1_000L))
        assertEquals("Too many attempts. Try again in 30s", throttle.countdownText(1_000L))
        repeat(5) { throttle.recordFailure(40_000L) }
        assertEquals(60_000L, throttle.remainingMs(40_000L))
        throttle.recordSuccess()
        assertEquals(0, throttle.consecutiveFailures)
    }

    @Test
    fun lockOnExitRequiresUnlockAgain() {
        val lock = PinLock()
        lock.enable()
        lock.unlock()
        assertFalse(lock.requiresUnlock)
        lock.lock()
        assertTrue(lock.requiresUnlock)
    }
}
