package com.ihvbd.controller.debug

data class AppEvent(
    val timestampMs: Long,
    val category: String,
    val message: String,
)

object AppEventLog {
    const val LIMIT = 2_000
    private val events = ArrayDeque<AppEvent>()

    @Synchronized
    fun add(category: String, message: String, timestampMs: Long = System.currentTimeMillis()) {
        events.addLast(AppEvent(timestampMs, category, DebugRedaction.redact(message)))
        while (events.size > LIMIT) events.removeFirst()
    }

    fun addCaught(category: String, error: Throwable) {
        val stack = error.stackTraceToString().lineSequence().take(12).joinToString(" | ")
        add(category, "${error.javaClass.simpleName}: ${error.message ?: "-"} $stack")
    }

    @Synchronized
    fun snapshot(): List<AppEvent> = events.toList()

    @Synchronized
    fun clear() {
        events.clear()
    }
}
