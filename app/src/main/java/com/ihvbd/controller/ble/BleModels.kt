package com.ihvbd.controller.ble

data class ScannedBoard(
    val mac: String,
    val name: String,
    val rssi: Int,
    val matchesBoard: Boolean,
)

enum class LinkState {
    DISCONNECTED,
    SCANNING,
    CONNECTING,
    AUTHENTICATING,
    CONNECTED,
    RECONNECTING,
}

data class DiagLine(
    val timestampMs: Long,
    val direction: Direction,
    val payload: String,
) {
    enum class Direction { TX, RX, INFO }
}

data class PasswordPrompt(
    val mac: String,
    val reason: String,
    val prefill: String,
)
