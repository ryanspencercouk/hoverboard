package com.ihvbd.controller.ble

object LinkWatchdog {
    const val NOTIFICATION_TIMEOUT_MS = 8_000L
    const val POLL_INTERVAL_MS = 500L

    fun shouldDrop(receivedAnyNotify: Boolean, lastRxAtMs: Long, nowMs: Long): Boolean {
        if (!receivedAnyNotify) return false
        return nowMs - lastRxAtMs > NOTIFICATION_TIMEOUT_MS
    }

    fun dropReason(): String = "No notifications for 8s, dropping link"
}
