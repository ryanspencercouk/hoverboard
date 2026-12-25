package com.ihvbd.controller.protocol

object LowBattery {
    const val ALERT_AT_OR_BELOW = 20
    const val RESET_ABOVE = 25

    fun shouldAlert(connected: Boolean, batteryPercent: Int?, alreadyAlerted: Boolean): Boolean {
        if (!connected || alreadyAlerted) return false
        val battery = batteryPercent ?: return false
        return battery in 1..ALERT_AT_OR_BELOW
    }

    fun shouldReset(batteryPercent: Int?): Boolean {
        val battery = batteryPercent ?: return false
        return battery > RESET_ABOVE
    }
}
