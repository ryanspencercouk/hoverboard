package com.ihvbd.controller.debug

data class DebugReportInput(
    val appSnapshot: List<String>,
    val appState: List<String>,
    val crashReport: String?,
    val bleSnapshot: List<String>,
    val appEvents: List<AppEvent>,
    val bleEvents: List<String>,
)

object DebugReportFormatter {
    fun format(input: DebugReportInput): String = buildString {
        appendLine("Hoverboard debug report")
        appendLine()
        appendLine("== App & Device Snapshot ==")
        input.appSnapshot.forEach { appendLine(DebugRedaction.redact(it)) }
        appendLine()
        appendLine("== App State & Updater Diagnostics ==")
        input.appState.forEach { appendLine(DebugRedaction.redact(it)) }
        appendLine()
        appendLine("== Previous Crash Report ==")
        appendLine(input.crashReport?.let(DebugRedaction::redact) ?: "none")
        appendLine()
        appendLine("== BLE Integration Diagnostics ==")
        input.bleSnapshot.forEach { appendLine(DebugRedaction.redact(it)) }
        appendLine()
        appendLine("== App Event Log ==")
        if (input.appEvents.isEmpty()) appendLine("none")
        input.appEvents.forEach { event ->
            appendLine("${event.timestampMs}  ${event.category}  ${DebugRedaction.redact(event.message)}")
        }
        appendLine()
        appendLine("== Interleaved App + BLE Events ==")
        if (input.bleEvents.isEmpty()) appendLine("none")
        input.bleEvents.forEach { appendLine(DebugRedaction.redact(it)) }
    }

    fun fileName(timestampMs: Long = System.currentTimeMillis()): String {
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US)
            .format(java.util.Date(timestampMs))
        return "hoverboard-debug-$stamp.txt"
    }
}
