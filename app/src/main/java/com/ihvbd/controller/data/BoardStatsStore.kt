package com.ihvbd.controller.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class BoardStatsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _stats = MutableStateFlow(BoardStatsCodec.decode(prefs.getString(KEY_STATS, null)))
    val stats: StateFlow<List<BoardStats>> = _stats.asStateFlow()

    fun get(mac: String?): BoardStats = BoardStatsCodec.get(_stats.value, mac)

    fun recordSessionStart(mac: String) {
        persist(BoardStatsCodec.recordSessionStart(_stats.value, mac))
    }

    fun recordTopSpeed(mac: String, speedRaw: Float) {
        persist(BoardStatsCodec.recordTopSpeed(_stats.value, mac, speedRaw))
    }

    fun recordLongestRide(mac: String, tripRaw: Float) {
        persist(BoardStatsCodec.recordLongestRide(_stats.value, mac, tripRaw))
    }

    fun reset(mac: String) {
        persist(BoardStatsCodec.reset(_stats.value, mac))
    }

    private fun persist(next: List<BoardStats>) {
        if (next == _stats.value) return
        _stats.value = next
        prefs.edit().putString(KEY_STATS, BoardStatsCodec.encode(next)).apply()
    }

    companion object {
        private const val PREFS = "board_stats"
        private const val KEY_STATS = "stats"
    }
}
