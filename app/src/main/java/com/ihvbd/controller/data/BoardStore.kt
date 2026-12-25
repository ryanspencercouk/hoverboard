package com.ihvbd.controller.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class BoardStore(
    context: Context,
    private val passwords: PasswordStore,
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _boards = MutableStateFlow(BoardProfiles.decode(prefs.getString(KEY_BOARDS, null)))
    val boards: StateFlow<List<BoardProfile>> = _boards.asStateFlow()

    fun remember(mac: String, advertisedName: String) {
        persist(BoardProfiles.upsert(_boards.value, mac, advertisedName))
    }

    fun rename(mac: String, nickname: String) {
        persist(BoardProfiles.rename(_boards.value, mac, nickname))
    }

    fun forget(mac: String) {
        persist(BoardProfiles.forget(_boards.value, mac))
        passwords.remove(mac)
    }

    fun profile(mac: String?): BoardProfile? =
        mac?.let { key -> _boards.value.firstOrNull { it.mac.equals(key, ignoreCase = true) } }

    private fun persist(next: List<BoardProfile>) {
        _boards.value = next
        prefs.edit().putString(KEY_BOARDS, BoardProfiles.encode(next)).apply()
    }

    companion object {
        private const val PREFS = "saved_boards"
        private const val KEY_BOARDS = "boards"
    }
}
