package com.ihvbd.controller.debug

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.ihvbd.controller.BuildConfig
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object DebugSnapshotCollector {
    fun collect(context: Context): List<String> {
        val app = context.applicationContext
        val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val local = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US)
        val now = Date()
        val adapter = app.getSystemService(BluetoothManager::class.java)?.adapter
        val location = app.getSystemService(LocationManager::class.java)
        return listOf(
            "versionName=${BuildConfig.VERSION_NAME}",
            "versionCode=${BuildConfig.VERSION_CODE}",
            "buildType=${BuildConfig.BUILD_TYPE}",
            "packageName=${app.packageName}",
            "signingCertSha256=${signingSha256(app)}",
            "exportUtc=${utc.format(now)}",
            "exportLocal=${local.format(now)}",
            "androidRelease=${Build.VERSION.RELEASE}",
            "sdkInt=${Build.VERSION.SDK_INT}",
            "manufacturer=${Build.MANUFACTURER}",
            "model=${Build.MODEL}",
            "permission.BLUETOOTH_SCAN=${permissionState(app, Manifest.permission.BLUETOOTH_SCAN, minSdk = 31)}",
            "permission.BLUETOOTH_CONNECT=${permissionState(app, Manifest.permission.BLUETOOTH_CONNECT, minSdk = 31)}",
            "permission.ACCESS_FINE_LOCATION=${permissionState(app, Manifest.permission.ACCESS_FINE_LOCATION)}",
            "permission.REQUEST_INSTALL_PACKAGES=${installPermissionState(app)}",
            "permission.POST_NOTIFICATIONS=${permissionState(app, Manifest.permission.POST_NOTIFICATIONS, minSdk = 33)}",
            "bluetoothAdapter=${bluetoothState(adapter)}",
            "locationEnabled=${locationEnabled(location)}",
        )
    }

    private fun permissionState(context: Context, permission: String, minSdk: Int = 1): String {
        if (Build.VERSION.SDK_INT < minSdk) return "not_required"
        return if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
            "granted"
        } else {
            "denied"
        }
    }

    private fun installPermissionState(context: Context): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (context.packageManager.canRequestPackageInstalls()) "granted" else "denied"
        } else {
            "not_required"
        }
    }

    private fun bluetoothState(adapter: BluetoothAdapter?): String {
        if (adapter == null) return "unavailable"
        return when (adapter.state) {
            BluetoothAdapter.STATE_ON -> "on"
            BluetoothAdapter.STATE_OFF -> "off"
            BluetoothAdapter.STATE_TURNING_ON -> "turning_on"
            BluetoothAdapter.STATE_TURNING_OFF -> "turning_off"
            else -> "state=${adapter.state}"
        }
    }

    private fun locationEnabled(manager: LocationManager?): Boolean {
        if (manager == null) return false
        return if (Build.VERSION.SDK_INT >= 28) {
            manager.isLocationEnabled
        } else {
            @Suppress("DEPRECATION")
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }

    private fun signingSha256(context: Context): String = runCatching {
        val pm = context.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo
                ?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
        }
        val cert = signatures?.firstOrNull()?.toByteArray() ?: return@runCatching "unavailable"
        MessageDigest.getInstance("SHA-256").digest(cert).joinToString("") { "%02X".format(it) }
    }.getOrDefault("unavailable")
}
