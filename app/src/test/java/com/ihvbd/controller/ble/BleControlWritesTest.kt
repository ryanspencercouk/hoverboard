package com.ihvbd.controller.ble

import com.ihvbd.controller.protocol.Commands
import com.ihvbd.controller.protocol.Gear
import com.ihvbd.controller.protocol.RidingPreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BleControlWritesTest {
    @Test
    fun setGearCatchesDisconnectedWrite() = runTest {
        val writes = failingWrites()
        val result = BleWriteGuard.run { writes.setGear(Gear.SPORT, Gear.BEGINNER) }
        assertTrue(result.isFailure)
        assertEquals("GATT dropped", result.exceptionOrNull()?.message)
    }

    @Test
    fun applyHeldTargetsCatchesWriteFailure() = runTest {
        val writes = failingWrites()
        val result = BleWriteGuard.run {
            writes.applyHeldTargets("preset Indoor", RidingPreset.INDOOR.frames(Gear.BEGINNER))
        }
        assertTrue(result.isFailure)
        assertEquals("GATT dropped", result.exceptionOrNull()?.message)
    }

    @Test
    fun setUnitsCatchesWriteFailure() = runTest {
        val writes = failingWrites()
        val result = BleWriteGuard.run { writes.setUnits(true) }
        assertTrue(result.isFailure)
    }

    @Test
    fun cancellationStillPropagates() = runTest {
        try {
            BleWriteGuard.run { throw CancellationException("cancelled") }
            fail("CancellationException should propagate")
        } catch (cancelled: CancellationException) {
            assertEquals("cancelled", cancelled.message)
        }
    }

    @Test
    fun successfulGearWritesStayUncaught() = runTest {
        val sent = mutableListOf<String>()
        val writes = BleControlWrites(
            writeBytes = { bytes, _ -> sent += Commands.toHex(bytes) },
            writeText = { },
            pause = { },
        )
        val result = BleWriteGuard.run { writes.setGear(Gear.SPORT, Gear.BEGINNER) }
        assertTrue(result.isSuccess)
        assertEquals(Commands.gearUpSequence().map(Commands::toHex), sent)
    }

    private fun failingWrites() = BleControlWrites(
        writeBytes = { _, _ -> error("GATT dropped") },
        writeText = { error("Not connected") },
        pause = { },
    )
}
