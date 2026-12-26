package com.ihvbd.controller.data

data class BoardStats(
    val mac: String,
    val topSpeedRaw: Float = 0f,
    val longestRideRaw: Float = 0f,
    val totalSessions: Int = 0,
) {
    val hasScores: Boolean
        get() = topSpeedRaw > 0f || longestRideRaw > 0f || totalSessions > 0
}

object BoardStatsCodec {
    fun encode(stats: List<BoardStats>): String =
        stats.joinToString("\n") { item ->
            listOf(
                item.mac.uppercase(),
                item.topSpeedRaw.toString(),
                item.longestRideRaw.toString(),
                item.totalSessions.toString(),
            ).joinToString("\t")
        }

    fun decode(raw: String?): List<BoardStats> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 4 || parts[0].isBlank()) return@mapNotNull null
            val top = parts[1].toFloatOrNull() ?: return@mapNotNull null
            val ride = parts[2].toFloatOrNull() ?: return@mapNotNull null
            val sessions = parts[3].toIntOrNull() ?: return@mapNotNull null
            BoardStats(
                mac = parts[0].uppercase(),
                topSpeedRaw = top.coerceAtLeast(0f),
                longestRideRaw = ride.coerceAtLeast(0f),
                totalSessions = sessions.coerceAtLeast(0),
            )
        }.toList()
    }

    fun get(current: List<BoardStats>, mac: String?): BoardStats {
        val key = mac?.uppercase().orEmpty()
        if (key.isBlank()) return BoardStats(mac = "")
        return current.firstOrNull { it.mac == key } ?: BoardStats(mac = key)
    }

    fun upsert(current: List<BoardStats>, next: BoardStats): List<BoardStats> {
        val key = next.mac.uppercase()
        if (key.isBlank()) return current
        return current.filterNot { it.mac == key } + next.copy(mac = key)
    }

    fun recordSessionStart(current: List<BoardStats>, mac: String): List<BoardStats> {
        val existing = get(current, mac)
        return upsert(current, existing.copy(totalSessions = existing.totalSessions + 1))
    }

    fun recordTopSpeed(current: List<BoardStats>, mac: String, speedRaw: Float): List<BoardStats> {
        if (speedRaw <= 0f) return current
        val existing = get(current, mac)
        if (speedRaw <= existing.topSpeedRaw) return current
        return upsert(current, existing.copy(topSpeedRaw = speedRaw))
    }

    fun recordLongestRide(current: List<BoardStats>, mac: String, tripRaw: Float): List<BoardStats> {
        if (tripRaw <= 0f) return current
        val existing = get(current, mac)
        if (tripRaw <= existing.longestRideRaw) return current
        return upsert(current, existing.copy(longestRideRaw = tripRaw))
    }

    fun reset(current: List<BoardStats>, mac: String): List<BoardStats> {
        val key = mac.uppercase()
        return current.filterNot { it.mac == key }
    }

    fun formatSessionTime(elapsedMs: Long): String {
        val totalSeconds = (elapsedMs / 1_000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }
}

class RideSessionTracker {
    var active: Boolean = false
        private set
    var mac: String? = null
        private set
    var startedAtMs: Long = 0L
        private set
    var peakSpeedRaw: Float = 0f
        private set
    var peakTripRaw: Float = 0f
        private set

    fun onConnected(mac: String, nowMs: Long): Boolean {
        val key = mac.uppercase()
        if (active && this.mac == key) return false
        active = true
        this.mac = key
        startedAtMs = nowMs
        peakSpeedRaw = 0f
        peakTripRaw = 0f
        return true
    }

    fun onDisconnected() {
        active = false
        mac = null
        startedAtMs = 0L
        peakSpeedRaw = 0f
        peakTripRaw = 0f
    }

    fun elapsedMs(nowMs: Long): Long {
        if (!active) return 0L
        return (nowMs - startedAtMs).coerceAtLeast(0L)
    }

    fun noteSpeed(speedRaw: Float?): Float {
        val value = speedRaw ?: return peakSpeedRaw
        if (value > peakSpeedRaw) peakSpeedRaw = value
        return peakSpeedRaw
    }

    fun noteTrip(tripRaw: Float?): Float {
        val value = tripRaw ?: return peakTripRaw
        if (value > peakTripRaw) peakTripRaw = value
        return peakTripRaw
    }
}
