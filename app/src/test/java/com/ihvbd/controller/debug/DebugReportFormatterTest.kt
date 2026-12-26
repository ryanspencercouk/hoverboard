package com.ihvbd.controller.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugReportFormatterTest {
    @Test
    fun redactsPasscodesAndPins() {
        assertEquals("CODE=******", DebugRedaction.redact("CODE=123456"))
        assertEquals("SC+******", DebugRedaction.redact("SC+654321"))
        assertEquals("PIN=****", DebugRedaction.redact("Parent PIN=2468"))
        assertEquals("PIN=****", DebugRedaction.redact("pinDraft=1357"))
        assertEquals("pinDraft=<redacted>", DebugRedaction.redactPinDrafts("pinDraft", "1357"))
    }

    @Test
    fun formatsSnapshotWithoutLeakingSecrets() {
        val text = DebugReportFormatter.format(
            DebugReportInput(
                appSnapshot = listOf("versionName=1.5.2", "CODE=000000"),
                appState = listOf("parentPinEnabled=true", "pinDraft=9999"),
                crashReport = "message=boom",
                bleSnapshot = listOf("scanning=false"),
                appEvents = listOf(AppEvent(1L, "ui", "Connect All")),
                bleEvents = listOf("TX CODE=000000"),
            ),
        )
        assertTrue(text.contains("== App & Device Snapshot =="))
        assertTrue(text.contains("versionName=1.5.2"))
        assertTrue(text.contains("CODE=******"))
        assertFalse(text.contains("CODE=000000"))
        assertFalse(text.contains("9999"))
        assertTrue(text.contains("Connect All"))
        assertTrue(text.contains("parentPinEnabled=true"))
        assertTrue(DebugReportFormatter.fileName(0L).startsWith("hoverboard-debug-"))
        assertTrue(DebugReportFormatter.fileName(0L).endsWith(".txt"))
    }
}
