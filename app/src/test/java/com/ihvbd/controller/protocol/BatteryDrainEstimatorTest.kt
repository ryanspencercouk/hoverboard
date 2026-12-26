package com.ihvbd.controller.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BatteryDrainEstimatorTest {
    @Test
    fun waitsForTwoPercentOverTwoMinutes() {
        val estimator = BatteryDrainEstimator()
        val start = 1_000_000L
        assertEquals("Est. —", estimator.onLink(true, "AA:01", 80, start).label)
        assertEquals("Est. —", estimator.onLink(true, "AA:01", 79, start + 60_000L).label)
        assertEquals("Est. —", estimator.onLink(true, "AA:01", 78, start + 90_000L).label)
        assertNull(estimator.estimate.remainingMinutes)

        val ready = estimator.onLink(true, "AA:01", 78, start + 120_000L)
        // 2% in 2 minutes = 1%/min; usable 68% -> 68 min
        assertEquals(68, ready.remainingMinutes)
        assertEquals("~68 min left", ready.label)
    }

    @Test
    fun estimatesDownToTenPercentReserveAndResetsOnDisconnect() {
        val estimator = BatteryDrainEstimator()
        val start = 5_000L
        estimator.onLink(true, "AA:01", 50, start)
        val estimate = estimator.onLink(true, "AA:01", 46, start + 180_000L)
        // 4% in 3 minutes = 1.333%/min; usable 36% -> 27 min
        assertEquals(27, estimate.remainingMinutes)

        estimator.onLink(false, null, null, start + 181_000L)
        assertEquals("Est. —", estimator.estimate.label)

        estimator.onLink(true, "AA:02", 20, start + 200_000L)
        estimator.onLink(true, "AA:02", 18, start + 320_000L)
        assertEquals(8, estimator.estimate.remainingMinutes)

        estimator.onLink(true, "AA:02", 10, start + 400_000L)
        assertEquals(0, estimator.estimate.remainingMinutes)
        assertEquals("~0 min left", estimator.estimate.label)
    }

    @Test
    fun ignoresGuessingWhenBatteryRisesOrMacChanges() {
        val estimator = BatteryDrainEstimator()
        estimator.onLink(true, "AA:01", 40, 0L)
        estimator.onLink(true, "AA:01", 38, 130_000L)
        // 2% in 130s; usable 28% -> ~30 min
        assertEquals("~30 min left", estimator.estimate.label)

        estimator.onLink(true, "AA:01", 42, 140_000L)
        assertEquals("Est. —", estimator.estimate.label)

        estimator.onLink(true, "AA:01", 40, 270_000L)
        estimator.onLink(true, "BB:02", 40, 271_000L)
        assertEquals("Est. —", estimator.estimate.label)
    }
}
