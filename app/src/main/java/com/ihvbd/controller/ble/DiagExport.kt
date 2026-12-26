package com.ihvbd.controller.ble

import com.ihvbd.controller.debug.DebugRedaction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DiagExport {
    fun format(
        lines: List<DiagLine>,
        deviceName: String?,
        mac: String?,
        model: String?,
        writeInfo: String?,
        authSummary: String?,
        linkState: String?,
    ): String {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        return buildString {
            appendLine("iHVBD BLE diagnostic log")
            appendLine("deviceName=${deviceName ?: "-"}")
            appendLine("mac=${mac ?: "-"}")
            appendLine("model=${model ?: "-"}")
            appendLine("link=${linkState ?: "-"}")
            appendLine("mutualAuth=${authSummary ?: "-"}")
            appendLine("writeCharacteristic=${writeInfo ?: "-"}")
            appendLine("entries=${lines.size}")
            appendLine("---")
            lines.forEach { line ->
                append(time.format(Date(line.timestampMs)))
                append("  ")
                append(line.direction)
                append("  ")
                appendLine(DebugRedaction.redact(line.payload))
            }
        }
    }
}
