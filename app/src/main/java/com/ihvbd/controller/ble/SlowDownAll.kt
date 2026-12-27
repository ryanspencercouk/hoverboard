package com.ihvbd.controller.ble

data class BoardWriteResult(
    val nickname: String,
    val success: Boolean,
)

object SlowDownAll {
    fun summarize(results: List<BoardWriteResult>): String {
        if (results.isEmpty()) return "No boards connected"
        val failed = results.filterNot { it.success }
        val succeeded = results.filter { it.success }
        return when {
            failed.isEmpty() && results.size == 1 -> "Slowed down ${results.first().nickname}"
            failed.isEmpty() -> "Slowed down all ${results.size} boards"
            succeeded.isEmpty() -> "Slow Down failed for ${failed.joinToString { it.nickname }}"
            else -> "Slowed down ${succeeded.joinToString { it.nickname }}; ${failed.joinToString { it.nickname }} failed"
        }
    }
}
