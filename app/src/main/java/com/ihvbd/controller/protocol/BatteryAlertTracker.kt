package com.ihvbd.controller.protocol

class BatteryAlertTracker {
    var alerted: Boolean = false
        private set
    var bannerVisible: Boolean = false
        private set
    private var sessionMac: String? = null

    fun onLink(connected: Boolean, mac: String?, batteryPercent: Int?): Boolean {
        if (!connected) {
            resetSession()
            return false
        }
        if (mac != null && sessionMac != null && !mac.equals(sessionMac, ignoreCase = true)) {
            resetSession()
        }
        if (mac != null) sessionMac = mac
        if (LowBattery.shouldReset(batteryPercent)) {
            alerted = false
            bannerVisible = false
            return false
        }
        if (LowBattery.shouldAlert(connected = true, batteryPercent = batteryPercent, alreadyAlerted = alerted)) {
            alerted = true
            bannerVisible = true
            return true
        }
        return false
    }

    fun dismiss() {
        bannerVisible = false
    }

    private fun resetSession() {
        alerted = false
        bannerVisible = false
        sessionMac = null
    }
}
