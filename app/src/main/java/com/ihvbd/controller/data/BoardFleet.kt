package com.ihvbd.controller.data

import com.ihvbd.controller.protocol.BoardTelemetry

data class BoardSessionState(
    val mac: String,
    val telemetry: BoardTelemetry = BoardTelemetry(),
    val sessionElapsedMs: Long = 0L,
    val stats: BoardStats = BoardStats(mac = mac),
)

class BoardFleet {
    private val sessions = linkedMapOf<String, BoardSessionState>()

    fun snapshot(): List<BoardSessionState> = sessions.values.toList()

    fun get(mac: String): BoardSessionState? = sessions[mac.uppercase()]

    fun upsert(mac: String, transform: (BoardSessionState) -> BoardSessionState) {
        val key = mac.uppercase()
        val current = sessions[key] ?: BoardSessionState(mac = key)
        sessions[key] = transform(current).copy(mac = key)
    }

    fun remove(mac: String) {
        sessions.remove(mac.uppercase())
    }

    fun connectedMacs(): List<String> = sessions.keys.toList()
}
