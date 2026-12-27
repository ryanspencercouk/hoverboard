package com.ihvbd.controller.ble

import kotlin.math.min
import kotlin.random.Random

object ReconnectPolicy {
    const val MAX_ATTEMPTS = 5
    const val BASE_DELAY_MS = 500L
    const val MAX_DELAY_MS = 8_000L
    const val SCAN_TIMEOUT_MS = 20_000L

    fun shouldRetry(attempt: Int): Boolean = attempt in 1..MAX_ATTEMPTS

    fun delayMs(attempt: Int, jitterFraction: Double = Random.nextDouble()): Long {
        val exp = BASE_DELAY_MS * (1L shl (attempt - 1).coerceAtLeast(0))
        val capped = min(exp, MAX_DELAY_MS)
        val jitter = (capped * 0.2 * jitterFraction.coerceIn(0.0, 1.0)).toLong()
        return capped + jitter
    }
}
