package com.ihvbd.controller.protocol

class PinLock(
    enabled: Boolean = false,
) {
    var enabled: Boolean = enabled
        private set
    var unlocked: Boolean = false
        private set

    val requiresUnlock: Boolean
        get() = enabled && !unlocked

    fun enable() {
        enabled = true
        unlocked = false
    }

    fun disable() {
        enabled = false
        unlocked = false
    }

    fun unlock() {
        if (enabled) unlocked = true
    }

    fun lock() {
        unlocked = false
    }
}
