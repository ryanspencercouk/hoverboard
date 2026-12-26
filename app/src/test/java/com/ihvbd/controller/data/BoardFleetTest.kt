package com.ihvbd.controller.data

import com.ihvbd.controller.protocol.BoardTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BoardFleetTest {
    private val jack = "AA:BB:CC:DD:EE:01"
    private val charlie = "AA:BB:CC:DD:EE:02"

    @Test
    fun twoBoardsKeepIndependentSpeedBatteryAndStats() {
        val fleet = BoardFleet()
        fleet.upsert(jack) {
            it.copy(
                telemetry = BoardTelemetry(batteryPercent = 84, speedRaw = 12.0f, tripRaw = 1.4f),
                sessionElapsedMs = 65_000L,
                stats = BoardStats(jack, topSpeedRaw = 12.0f, longestRideRaw = 1.4f, totalSessions = 3),
            )
        }
        fleet.upsert(charlie) {
            it.copy(
                telemetry = BoardTelemetry(batteryPercent = 61, speedRaw = 7.5f, tripRaw = 0.6f),
                sessionElapsedMs = 12_000L,
                stats = BoardStats(charlie, topSpeedRaw = 9.1f, longestRideRaw = 2.2f, totalSessions = 5),
            )
        }

        val jackState = fleet.get(jack.lowercase())!!
        val charlieState = fleet.get(charlie)!!
        assertEquals(84, jackState.telemetry.batteryPercent)
        assertEquals(12.0f, jackState.telemetry.speedRaw)
        assertEquals(3, jackState.stats.totalSessions)
        assertEquals(61, charlieState.telemetry.batteryPercent)
        assertEquals(7.5f, charlieState.telemetry.speedRaw)
        assertEquals(5, charlieState.stats.totalSessions)
        assertEquals(2, fleet.snapshot().size)

        fleet.upsert(jack) { it.copy(telemetry = it.telemetry.copy(speedRaw = 13.2f, batteryPercent = 83)) }
        assertEquals(13.2f, fleet.get(jack)!!.telemetry.speedRaw)
        assertEquals(7.5f, fleet.get(charlie)!!.telemetry.speedRaw)
        assertEquals(61, fleet.get(charlie)!!.telemetry.batteryPercent)

        fleet.remove(jack)
        assertNull(fleet.get(jack))
        assertEquals(1, fleet.snapshot().size)
        assertEquals(charlie, fleet.connectedMacs().single())
    }
}
