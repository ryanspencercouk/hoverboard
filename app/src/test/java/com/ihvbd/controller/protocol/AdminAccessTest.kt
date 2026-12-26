package com.ihvbd.controller.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminAccessTest {
    @Test
    fun kidTabsAreDashboardAndLightsOnly() {
        assertEquals(listOf("Dashboard", "Lights"), AdminAccess.kidTabs)
        assertFalse(AdminAccess.kidTabs.contains("Tuning"))
    }

    @Test
    fun adminOpensDirectlyUntilParentPinIsSet() {
        assertTrue(AdminAccess.canOpenAdmin(pinEnabled = false, pinUnlocked = false))
        assertFalse(AdminAccess.requiresPin(pinEnabled = false, pinUnlocked = false))
    }

    @Test
    fun parentPinGatesAdminUntilUnlockedThenLocksAgain() {
        val lock = PinLock()
        lock.enable()
        assertTrue(AdminAccess.requiresPin(lock.enabled, lock.unlocked))
        assertFalse(AdminAccess.canOpenAdmin(lock.enabled, lock.unlocked))

        lock.unlock()
        assertTrue(AdminAccess.canOpenAdmin(lock.enabled, lock.unlocked))

        lock.lock()
        assertTrue(AdminAccess.requiresPin(lock.enabled, lock.unlocked))
        assertFalse(AdminAccess.canOpenAdmin(lock.enabled, lock.unlocked))
    }
}
