package com.ihvbd.controller.data

import com.ihvbd.controller.protocol.CanonicalUnits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardStatsTest {
    private val jack = "AA:BB:CC:DD:EE:01"
    private val charlie = "AA:BB:CC:DD:EE:02"

    @Test
    fun persistRoundTripAndMacKeys() {
        var stats = emptyList<BoardStats>()
        stats = BoardStatsCodec.recordSessionStart(stats, jack.lowercase())
        stats = BoardStatsCodec.recordTopSpeed(stats, jack, 12.4f)
        stats = BoardStatsCodec.recordLongestRide(stats, jack, 3.2f)
        stats = BoardStatsCodec.recordSessionStart(stats, charlie)
        stats = BoardStatsCodec.recordTopSpeed(stats, charlie, 9.1f)

        val decoded = BoardStatsCodec.decode(BoardStatsCodec.encode(stats))
        assertEquals(2, decoded.size)
        assertEquals(12.4f, BoardStatsCodec.get(decoded, jack).topSpeedRaw)
        assertEquals(3.2f, BoardStatsCodec.get(decoded, "aa:bb:cc:dd:ee:01").longestRideRaw)
        assertEquals(1, BoardStatsCodec.get(decoded, jack).totalSessions)
        assertEquals(9.1f, BoardStatsCodec.get(decoded, charlie).topSpeedRaw)
        assertEquals(1, BoardStatsCodec.get(decoded, charlie).totalSessions)
        assertTrue(BoardStatsCodec.decode(null).isEmpty())
    }

    @Test
    fun highScoresOnlyMoveUpAndResetClearsOneBoard() {
        var stats = emptyList<BoardStats>()
        stats = BoardStatsCodec.recordTopSpeed(stats, jack, 8f)
        stats = BoardStatsCodec.recordTopSpeed(stats, jack, 7.5f)
        stats = BoardStatsCodec.recordLongestRide(stats, jack, 1.4f)
        stats = BoardStatsCodec.recordLongestRide(stats, jack, 1.1f)
        stats = BoardStatsCodec.recordSessionStart(stats, jack)
        stats = BoardStatsCodec.recordSessionStart(stats, jack)
        stats = BoardStatsCodec.recordTopSpeed(stats, charlie, 11f)

        val jackStats = BoardStatsCodec.get(stats, jack)
        assertEquals(8f, jackStats.topSpeedRaw)
        assertEquals(1.4f, jackStats.longestRideRaw)
        assertEquals(2, jackStats.totalSessions)

        stats = BoardStatsCodec.reset(stats, jack)
        assertFalse(BoardStatsCodec.get(stats, jack).hasScores)
        assertEquals(11f, BoardStatsCodec.get(stats, charlie).topSpeedRaw)
    }

    @Test
    fun sessionTrackerStartsOnceAndTracksPeaks() {
        val tracker = RideSessionTracker()
        assertTrue(tracker.onConnected(jack, nowMs = 1_000L))
        assertFalse(tracker.onConnected(jack.lowercase(), nowMs = 2_000L))
        assertEquals(4_000L, tracker.elapsedMs(5_000L))
        assertEquals(6.2f, tracker.noteSpeed(6.2f))
        assertEquals(6.2f, tracker.noteSpeed(5.0f))
        assertEquals(2.5f, tracker.noteTrip(2.5f))
        tracker.onDisconnected()
        assertEquals(0L, tracker.elapsedMs(9_000L))
        assertTrue(tracker.onConnected(charlie, nowMs = 10_000L))
        assertEquals("1:05", BoardStatsCodec.formatSessionTime(65_000L))
        assertEquals("1:01:01", BoardStatsCodec.formatSessionTime(3_661_000L))
    }

    @Test
    fun canonicalTopSpeedSurvivesMixedUnitDisplayAndReset() {
        var stats = emptyList<BoardStats>()
        stats = BoardStatsCodec.recordTopSpeed(stats, jack, 16.1f)
        stats = BoardStatsCodec.recordTopSpeed(stats, charlie, 10f)
        val jackKmh = BoardStatsCodec.get(stats, jack).topSpeedRaw
        val charlieKmh = BoardStatsCodec.get(stats, charlie).topSpeedRaw
        assertEquals(16.1f, CanonicalUnits.fasterKmh(jackKmh, charlieKmh))
        assertEquals(16.1f, CanonicalUnits.displaySpeed(jackKmh, mph = false), 0.001f)
        assertEquals(9.982f, CanonicalUnits.displaySpeed(jackKmh, mph = true), 0.001f)
        stats = BoardStatsCodec.reset(stats, jack)
        assertEquals(0f, BoardStatsCodec.get(stats, jack).topSpeedRaw)
        assertEquals(10f, BoardStatsCodec.get(stats, charlie).topSpeedRaw)
    }
}
