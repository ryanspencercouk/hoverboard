package com.ihvbd.controller.protocol

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TuningPolicyTest {
    @Test
    fun maxSpeedSliderStaysEnabledInBeginnerWhenConnected() {
        assertTrue(TuningPolicy.maxSpeedSliderEnabled(connected = true))
        assertFalse(TuningPolicy.maxSpeedSliderEnabled(connected = false))
        assertTrue(TuningPolicy.canSendMaxSpeed(connected = true, gear = Gear.BEGINNER, level = 0))
        assertTrue(TuningPolicy.canSendMaxSpeed(connected = true, gear = Gear.BEGINNER, level = 4))
        assertTrue(TuningPolicy.canSendMaxSpeed(connected = true, gear = Gear.BEGINNER, level = 9))
        assertTrue(TuningPolicy.canSendMaxSpeed(connected = true, gear = Gear.SPORT, level = 6))
        assertFalse(TuningPolicy.canSendMaxSpeed(connected = false, gear = Gear.BEGINNER, level = 3))
        assertEqualsMaxSpeedFrame()
    }

    private fun assertEqualsMaxSpeedFrame() {
        org.junit.Assert.assertEquals("AA6F0608BB", Commands.toHex(Commands.maxSpeed(0)))
        org.junit.Assert.assertEquals("AA6F0A08BB", Commands.toHex(Commands.maxSpeed(4)))
    }
}
