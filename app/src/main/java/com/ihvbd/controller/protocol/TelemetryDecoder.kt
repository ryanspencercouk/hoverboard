package com.ihvbd.controller.protocol

data class ExtraSensor(
    val type: Int,
    val b2: Int,
    val b3: Int,
) {
    val u16: Int get() = (b2 shl 8) or b3
    val label: String get() = "Extra 0x${type.toString(16).uppercase()} (unverified)"
}

object TelemetryDecoder {
    private val EXTRA_TYPES = setOf(0xF4, 0xF5, 0xFA, 0xC0)

    fun isExtra(type: Int): Boolean = type in EXTRA_TYPES || type !in STANDARD_TYPES

    fun shouldRecordExtra(type: Int): Boolean = isExtra(type)

    fun summary(telemetry: BoardTelemetry, mph: Boolean): List<String> {
        val speedUnit = if (mph) "mph" else "km/h"
        val distUnit = if (mph) "mi" else "km"
        val lines = mutableListOf<String>()
        lines += "F1 Battery/Speed: ${telemetry.batteryPercent ?: "—"}% · ${
            TelemetryParser.displaySpeed(telemetry.speedRaw, mph).let { "%.1f".format(it) }
        } $speedUnit"
        lines += "F2 Odometer: ${
            telemetry.odometerRaw?.let { "%.1f %s".format(TelemetryParser.displayDistance(it, mph), distUnit) } ?: "—"
        }"
        lines += "F3 Trip: ${
            telemetry.tripRaw?.let { "%.1f %s".format(TelemetryParser.displayDistance(it, mph), distUnit) } ?: "—"
        }"
        lines += "F6 Gear/Power/Steering/Max: ${telemetry.gear?.label ?: "—"} · power ${telemetry.powerIntensity ?: "—"} · steering ${telemetry.steeringSensitivity ?: "—"} · max ${telemetry.maxSpeed ?: "—"}"
        lines += "F7 Power: ${
            when (telemetry.poweredOn) {
                true -> "On"
                false -> "Standby"
                null -> "—"
            }
        }"
        telemetry.extras.values.sortedBy { it.type }.forEach { extra ->
            lines += "${extra.label}: b2=${extra.b2} b3=${extra.b3} u16=${extra.u16}"
        }
        return lines
    }

    private val STANDARD_TYPES = setOf(0xF1, 0xF2, 0xF3, 0xF6, 0xF7)
}
