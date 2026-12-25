package com.ihvbd.controller.protocol

import org.junit.Assert.assertEquals
import org.junit.Test

class RidingPresetTest {
    @Test
    fun indoorBalancedOutdoorTargets() {
        assertEquals(Gear.BEGINNER, RidingPreset.INDOOR.gear)
        assertEquals(0, RidingPreset.INDOOR.maxSpeed)
        assertEquals(2, RidingPreset.INDOOR.power)
        assertEquals(4, RidingPreset.INDOOR.steering)

        assertEquals(Gear.SPORT, RidingPreset.BALANCED.gear)
        assertEquals(4, RidingPreset.BALANCED.maxSpeed)
        assertEquals(4, RidingPreset.BALANCED.power)
        assertEquals(8, RidingPreset.BALANCED.steering)

        assertEquals(Gear.SPORT, RidingPreset.OUTDOOR.gear)
        assertEquals(9, RidingPreset.OUTDOOR.maxSpeed)
        assertEquals(6, RidingPreset.OUTDOOR.power)
        assertEquals(9, RidingPreset.OUTDOOR.steering)
    }

    @Test
    fun framesSkipGearWhenAlreadySelectedAndSpaceIsStock() {
        assertEquals(200L, Commands.GEAR_FRAME_SPACING_MS)
        val indoorFromBeginner = RidingPreset.INDOOR.frames(Gear.BEGINNER).map(Commands::toHex)
        assertEquals(
            listOf(
                Commands.toHex(Commands.powerIntensity(2)),
                Commands.toHex(Commands.steeringSensitivity(4)),
                Commands.toHex(Commands.maxSpeed(0)),
            ),
            indoorFromBeginner,
        )

        val indoorFromSport = RidingPreset.INDOOR.frames(Gear.SPORT).map(Commands::toHex)
        assertEquals(Commands.gearDownSequence().map(Commands::toHex), indoorFromSport.take(3))
        assertEquals(Commands.toHex(Commands.maxSpeed(0)), indoorFromSport.last())

        val outdoorFromBeginner = RidingPreset.OUTDOOR.frames(Gear.BEGINNER).map(Commands::toHex)
        assertEquals(Commands.gearUpSequence().map(Commands::toHex), outdoorFromBeginner.take(3))
        assertEquals(
            listOf(
                Commands.toHex(Commands.powerIntensity(6)),
                Commands.toHex(Commands.steeringSensitivity(9)),
                Commands.toHex(Commands.maxSpeed(9)),
            ),
            outdoorFromBeginner.takeLast(3),
        )
    }
}
