package com.ihvbd.controller.data

import android.content.Context
import com.ihvbd.controller.protocol.RgbColour

class AppPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var lastMac: String?
        get() = prefs.getString(KEY_LAST_MAC, null)
        set(value) { prefs.edit().putString(KEY_LAST_MAC, value).apply() }

    var lastName: String?
        get() = prefs.getString(KEY_LAST_NAME, null)
        set(value) { prefs.edit().putString(KEY_LAST_NAME, value).apply() }

    var autoReconnect: Boolean
        get() = prefs.getBoolean(KEY_AUTO_RECONNECT, true)
        set(value) { prefs.edit().putBoolean(KEY_AUTO_RECONNECT, value).apply() }

    var skipMutualAuth: Boolean
        get() = prefs.getBoolean(KEY_SKIP_AUTH, false)
        set(value) { prefs.edit().putBoolean(KEY_SKIP_AUTH, value).apply() }

    var sendBgr: Boolean
        get() = prefs.getBoolean(KEY_SEND_BGR, true)
        set(value) { prefs.edit().putBoolean(KEY_SEND_BGR, value).apply() }

    var displayMph: Boolean
        get() = prefs.getBoolean(KEY_DISPLAY_MPH, false)
        set(value) { prefs.edit().putBoolean(KEY_DISPLAY_MPH, value).apply() }

    var showAllDevices: Boolean
        get() = prefs.getBoolean(KEY_SHOW_ALL, false)
        set(value) { prefs.edit().putBoolean(KEY_SHOW_ALL, value).apply() }

    var favouriteColours: List<RgbColour>
        get() = FavouriteColours.decode(prefs.getString(KEY_FAVOURITES, null))
        set(value) { prefs.edit().putString(KEY_FAVOURITES, FavouriteColours.encode(value)).apply() }

    companion object {
        private const val PREFS = "ihvbd_settings"
        private const val KEY_LAST_MAC = "last_mac"
        private const val KEY_LAST_NAME = "last_name"
        private const val KEY_AUTO_RECONNECT = "auto_reconnect"
        private const val KEY_SKIP_AUTH = "skip_mutual_auth"
        private const val KEY_SEND_BGR = "send_bgr"
        private const val KEY_DISPLAY_MPH = "display_mph"
        private const val KEY_SHOW_ALL = "show_all"
        private const val KEY_FAVOURITES = "favourite_colours"
    }
}
