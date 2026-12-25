package com.ihvbd.controller.protocol

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LowBatteryTest {
    @Test
    fun alertsOnceUntilResetOrReconnect() {
        assertTrue(LowBattery.shouldAlert(connected = true, batteryPercent = 20, alreadyAlerted = false))
        assertTrue(LowBattery.shouldAlert(connected = true, batteryPercent = 1, alreadyAlerted = false))
        assertFalse(LowBattery.shouldAlert(connected = true, batteryPercent = 0, alreadyAlerted = false))
        assertFalse(LowBattery.shouldAlert(connected = true, batteryPercent = 21, alreadyAlerted = false))
        assertFalse(LowBattery.shouldAlert(connected = false, batteryPercent = 10, alreadyAlerted = false))
        assertFalse(LowBattery.shouldAlert(connected = true, batteryPercent = 10, alreadyAlerted = true))
        assertTrue(LowBattery.shouldReset(26))
        assertFalse(LowBattery.shouldReset(25))
        assertFalse(LowBattery.shouldReset(20))
    }

    @Test
    fun trackerFiresOncePerConnectionUntilRecovery() {
        val tracker = BatteryAlertTracker()
        assertTrue(tracker.onLink(connected = true, mac = "AA:01", batteryPercent = 18))
        assertTrue(tracker.bannerVisible)
        assertFalse(tracker.onLink(connected = true, mac = "AA:01", batteryPercent = 17))
        tracker.dismiss()
        assertFalse(tracker.bannerVisible)
        assertFalse(tracker.onLink(connected = true, mac = "AA:01", batteryPercent = 16))

        assertFalse(tracker.onLink(connected = true, mac = "AA:01", batteryPercent = 26))
        assertTrue(tracker.onLink(connected = true, mac = "AA:01", batteryPercent = 20))

        tracker.onLink(connected = false, mac = null, batteryPercent = null)
        assertTrue(tracker.onLink(connected = true, mac = "AA:01", batteryPercent = 19))
    }
}
