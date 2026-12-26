package com.ihvbd.controller.protocol

data class BatteryEstimate(
    val remainingMinutes: Int? = null,
) {
    val label: String
        get() = remainingMinutes?.let { "~$it min left" } ?: "Est. —"
}

class BatteryDrainEstimator(
    private val minDropPercent: Int = MIN_DROP_PERCENT,
    private val minElapsedMs: Long = MIN_ELAPSED_MS,
    private val reservePercent: Int = RESERVE_PERCENT,
    private val emaAlpha: Float = EMA_ALPHA,
) {
    private var sessionMac: String? = null
    private var startedAtMs: Long? = null
    private var startBattery: Int? = null
    private var lastAtMs: Long? = null
    private var lastBattery: Int? = null
    private var smoothedDropPerMs: Float? = null
    var estimate: BatteryEstimate = BatteryEstimate()
        private set

    fun onLink(
        connected: Boolean,
        mac: String?,
        batteryPercent: Int?,
        nowMs: Long,
    ): BatteryEstimate {
        if (!connected) {
            reset()
            return estimate
        }
        if (mac != null && sessionMac != null && !mac.equals(sessionMac, ignoreCase = true)) {
            reset()
        }
        if (mac != null) sessionMac = mac.uppercase()
        val battery = batteryPercent?.coerceIn(0, 100) ?: return estimate
        sample(battery, nowMs)
        return estimate
    }

    fun reset() {
        sessionMac = null
        startedAtMs = null
        startBattery = null
        lastAtMs = null
        lastBattery = null
        smoothedDropPerMs = null
        estimate = BatteryEstimate()
    }

    private fun sample(battery: Int, nowMs: Long) {
        val previousBattery = lastBattery
        if (startedAtMs == null || startBattery == null) {
            startedAtMs = nowMs
            startBattery = battery
            lastAtMs = nowMs
            lastBattery = battery
            estimate = BatteryEstimate()
            return
        }

        if (previousBattery != null && battery >= previousBattery + CHARGE_RESET_PERCENT) {
            startedAtMs = nowMs
            startBattery = battery
            lastAtMs = nowMs
            lastBattery = battery
            smoothedDropPerMs = null
            estimate = BatteryEstimate()
            return
        }

        lastAtMs = nowMs
        lastBattery = battery

        val startAt = startedAtMs ?: return
        val startLevel = startBattery ?: return
        val elapsed = nowMs - startAt
        val drop = startLevel - battery
        if (drop < minDropPercent || elapsed < minElapsedMs) {
            estimate = BatteryEstimate()
            return
        }

        val instantRate = drop.toFloat() / elapsed.toFloat()
        val previousRate = smoothedDropPerMs
        val rate = if (previousRate == null) {
            instantRate
        } else {
            previousRate + emaAlpha * (instantRate - previousRate)
        }
        smoothedDropPerMs = rate
        estimate = BatteryEstimate(remainingMinutes = remainingMinutes(battery, rate))
    }

    private fun remainingMinutes(battery: Int, dropPerMs: Float): Int? {
        if (dropPerMs <= 0f) return null
        val usable = (battery - reservePercent).coerceAtLeast(0)
        if (usable == 0) return 0
        val minutes = usable / (dropPerMs * 60_000f)
        return kotlin.math.round(minutes).toInt().coerceAtLeast(1)
    }

    companion object {
        const val MIN_DROP_PERCENT = 2
        const val MIN_ELAPSED_MS = 120_000L
        const val RESERVE_PERCENT = 10
        const val EMA_ALPHA = 0.35f
        private const val CHARGE_RESET_PERCENT = 2
    }
}
