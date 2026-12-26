package com.ihvbd.controller.debug

object DebugRedaction {
    private val codeEquals = Regex("""(?i)CODE=\S+""")
    private val changePassword = Regex("""(?i)SC\+\S+""")
    private val pinAssignment = Regex(
        """(?i)\b(?:parent\s*)?pin(?:Draft|SetupDraft|SetupConfirm|CurrentDraft)?\s*[:=]\s*\S+""",
    )
    private val passwordDraft = Regex("""(?i)\b(?:boardPasswordDraft|lockPasswordDraft|lockOldDraft|lockNewDraft|passwordDraft)\s*[:=]\s*\S+""")

    fun redact(text: String): String {
        return text
            .replace(codeEquals, "CODE=******")
            .replace(changePassword, "SC+******")
            .replace(pinAssignment, "PIN=****")
            .replace(passwordDraft) { match ->
                match.value.substringBefore('=') + "=<redacted>"
            }
    }

    fun redactPinDrafts(label: String, value: String): String {
        if (value.isBlank()) return "$label=<empty>"
        return "$label=<redacted>"
    }
}
