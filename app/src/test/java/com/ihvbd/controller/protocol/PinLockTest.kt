package com.ihvbd.controller.protocol

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinLockTest {
    @Test
    fun disabledByDefaultAndLocksAfterEnable() {
        val lock = PinLock()
        assertFalse(lock.enabled)
        assertFalse(lock.requiresUnlock)

        lock.enable()
        assertTrue(lock.enabled)
        assertTrue(lock.requiresUnlock)

        lock.unlock()
        assertFalse(lock.requiresUnlock)

        lock.lock()
        assertTrue(lock.requiresUnlock)

        lock.disable()
        assertFalse(lock.enabled)
        assertFalse(lock.requiresUnlock)
    }
}
