package com.ihvbd.controller

import android.app.Application
import com.ihvbd.controller.ble.BleController
import com.ihvbd.controller.data.AppPreferences
import com.ihvbd.controller.data.BoardStatsStore
import com.ihvbd.controller.data.BoardStore
import com.ihvbd.controller.data.PasswordStore
import com.ihvbd.controller.data.PinStore

class HoverboardApp : Application() {
    lateinit var preferences: AppPreferences
        private set
    lateinit var passwords: PasswordStore
        private set
    lateinit var boards: BoardStore
        private set
    lateinit var boardStats: BoardStatsStore
        private set
    lateinit var pinStore: PinStore
        private set
    lateinit var ble: BleController
        private set

    override fun onCreate() {
        super.onCreate()
        preferences = AppPreferences(this)
        passwords = PasswordStore(this)
        boards = BoardStore(this, passwords)
        boardStats = BoardStatsStore(this)
        pinStore = PinStore(this)
        preferences.lastMac?.let { mac ->
            if (boards.profile(mac) == null) {
                boards.remember(mac, preferences.lastName ?: mac)
            }
        }
        ble = BleController(this, passwords, preferences, boards)
    }
}
