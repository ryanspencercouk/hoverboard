package com.ihvbd.controller.protocol

class PinThrottle(
    private val maxFailures: Int = 5,
    private val baseLockoutMs: Long = 30_000L,
) {
    var consecutiveFailures: Int = 0
        private set
    var lockoutCount: Int = 0
        private set
    var lockoutUntilMs: Long = 0L
        private set

    fun remainingMs(nowMs: Long): Long = (lockoutUntilMs - nowMs).coerceAtLeast(0L)

    fun isLocked(nowMs: Long): Boolean = remainingMs(nowMs) > 0L

    fun recordSuccess() {
        consecutiveFailures = 0
    }

    fun recordFailure(nowMs: Long): Long {
        if (isLocked(nowMs)) return remainingMs(nowMs)
        consecutiveFailures += 1
        if (consecutiveFailures >= maxFailures) {
            lockoutCount += 1
            consecutiveFailures = 0
            val duration = baseLockoutMs * lockoutCount
            lockoutUntilMs = nowMs + duration
            return duration
        }
        return 0L
    }

    fun countdownText(nowMs: Long): String? {
        val remaining = remainingMs(nowMs)
        if (remaining <= 0L) return null
        val seconds = ((remaining + 999L) / 1_000L).coerceAtLeast(1L)
        return "Too many attempts. Try again in ${seconds}s"
    }
}
