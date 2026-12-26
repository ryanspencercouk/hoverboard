package com.ihvbd.controller.protocol

object TuningPolicy {
    fun maxSpeedSliderEnabled(connected: Boolean): Boolean = connected

    fun canSendMaxSpeed(connected: Boolean, gear: Gear?, level: Int): Boolean {
        if (!connected) return false
        if (level !in 0..9) return false
        // Real boards accept AA6F writes in Beginner gear; do not require Sport.
        return gear == null || gear == Gear.BEGINNER || gear == Gear.SPORT
    }
}
