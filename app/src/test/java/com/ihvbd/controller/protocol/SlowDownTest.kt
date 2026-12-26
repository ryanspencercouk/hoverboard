package com.ihvbd.controller.protocol

import org.junit.Assert.assertEquals
import org.junit.Test

class SlowDownTest {
    @Test
    fun slowDownTargetsMatchIndoorSafetyValues() {
        assertEquals(Gear.BEGINNER, SlowDown.gear)
        assertEquals(0, SlowDown.MAX_SPEED)
        assertEquals(2, SlowDown.POWER)
        assertEquals(4, SlowDown.STEERING)
        assertEquals("Slow Down", SlowDown.LABEL)
    }

    @Test
    fun slowDownSequenceFromSportAndBeginner() {
        val fromSport = SlowDown.frames(Gear.SPORT).map(Commands::toHex)
        assertEquals(Commands.gearDownSequence().map(Commands::toHex), fromSport.take(3))
        assertEquals(
            listOf(
                Commands.toHex(Commands.powerIntensity(2)),
                Commands.toHex(Commands.steeringSensitivity(4)),
                Commands.toHex(Commands.maxSpeed(0)),
            ),
            fromSport.takeLast(3),
        )

        val fromBeginner = SlowDown.frames(Gear.BEGINNER).map(Commands::toHex)
        assertEquals(
            listOf(
                Commands.toHex(Commands.powerIntensity(2)),
                Commands.toHex(Commands.steeringSensitivity(4)),
                Commands.toHex(Commands.maxSpeed(0)),
            ),
            fromBeginner,
        )
        assertEquals("AA6F0608BB", fromBeginner.last())
    }
}
