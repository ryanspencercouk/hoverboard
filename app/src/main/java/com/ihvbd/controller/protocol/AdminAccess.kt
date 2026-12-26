package com.ihvbd.controller.protocol

object AdminAccess {
    val kidTabs: List<String> = listOf("Dashboard", "Lights")

    fun requiresPin(pinEnabled: Boolean, pinUnlocked: Boolean): Boolean =
        pinEnabled && !pinUnlocked

    fun canOpenAdmin(pinEnabled: Boolean, pinUnlocked: Boolean): Boolean =
        !requiresPin(pinEnabled, pinUnlocked)
}
