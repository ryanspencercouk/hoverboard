package com.ihvbd.controller.protocol

object ScanMatcher {
    fun matchesAdvertisement(
        serviceUuids: Collection<String>,
        rawRecord: ByteArray?,
        showAll: Boolean,
    ): Boolean {
        if (showAll) return true
        val target = HoverUuids.SERVICE.toString()
        if (serviceUuids.any { it.equals(target, ignoreCase = true) }) return true
        if (rawRecord == null || rawRecord.isEmpty()) return false
        val hex = rawRecord.joinToString("") { "%02X".format(it.toInt() and 0xFF) }
        if (hex.contains(HoverUuids.SERVICE_UUID_REVERSED_HEX)) return true
        val forward = HoverUuids.SERVICE.toString().replace("-", "").uppercase()
        return hex.contains(forward)
    }
}
