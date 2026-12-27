package com.ihvbd.controller.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.ihvbd.controller.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

sealed class InstallResult {
    data object Launched : InstallResult()
    data object NeedsUnknownSources : InstallResult()
    data class Failed(val message: String) : InstallResult()
}

class AppUpdater(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun shouldAutoCheck(nowMs: Long = System.currentTimeMillis()): Boolean {
        val last = prefs.getLong(KEY_LAST_CHECK, 0L)
        return last == 0L || nowMs - last >= CHECK_INTERVAL_MS
    }

    fun markChecked(nowMs: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_CHECK, nowMs).apply()
    }

    fun lastCheckMs(): Long = prefs.getLong(KEY_LAST_CHECK, 0L)

    fun lastFetchedVersion(): String? = prefs.getString(KEY_LAST_VERSION, null)

    fun lastError(): String? = prefs.getString(KEY_LAST_ERROR, null)

    fun recordSuccess(version: String) {
        prefs.edit()
            .putString(KEY_LAST_VERSION, version)
            .remove(KEY_LAST_ERROR)
            .apply()
    }

    fun recordError(message: String) {
        prefs.edit().putString(KEY_LAST_ERROR, message).apply()
    }

    fun dismissedTag(): String? = prefs.getString(KEY_DISMISSED_TAG, null)

    fun dismissTag(tag: String) {
        prefs.edit().putString(KEY_DISMISSED_TAG, tag).apply()
    }

    fun fetchLatest(): GithubRelease {
        if (!UpdateSecurity.isAllowedUrl(LATEST_URL)) error("Updater URL is not allowed")
        val connection = openAllowed(LATEST_URL, accept = "application/vnd.github+json", readTimeout = 12_000)
        try {
            val code = connection.responseCode
            if (code !in 200..299) error("GitHub HTTP $code")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return ReleaseParser.parse(body)
        } finally {
            connection.disconnect()
        }
    }

    fun downloadApk(release: GithubRelease, onProgress: (Float) -> Unit): File {
        val url = release.apkUrl ?: error("Release has no APK")
        val shaUrl = release.sha256Url ?: error("Release is missing the SHA-256 checksum file")
        if (!UpdateSecurity.isAllowedUrl(url) || !UpdateSecurity.isAllowedUrl(shaUrl)) {
            error("Update download host is not allowed")
        }
        val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
        updatesDir.listFiles()?.forEach { it.delete() }
        val target = File(updatesDir, "Hoverboard-${release.version}.apk")
        val connection = openAllowed(url, accept = "application/octet-stream", readTimeout = 30_000)
        try {
            val code = connection.responseCode
            if (code !in 200..299) error("Download HTTP $code")
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: release.apkSize
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (total > 0) onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
            onProgress(1f)
            verifyApk(target)
            val expected = fetchSha256(shaUrl)
            if (!UpdateSecurity.checksumMatches(target, expected)) {
                error("Downloaded APK failed SHA-256 verification")
            }
            val problem = ApkVerifier.validate(
                downloaded = inspectApk(target),
                installedPackage = BuildConfig.APPLICATION_ID,
                installedVersionCode = BuildConfig.VERSION_CODE.toLong(),
                installedSignerSha256 = installedSignerSha256(),
            )
            if (problem != null) error(problem)
            return target
        } catch (t: Throwable) {
            target.delete()
            throw t
        } finally {
            connection.disconnect()
        }
    }

    fun canInstallPackages(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun unknownSourcesIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${appContext.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun installApk(file: File): InstallResult {
        if (!file.exists() || file.length() <= 0L) {
            return InstallResult.Failed("Downloaded APK is missing")
        }
        val problem = runCatching {
            ApkVerifier.validate(
                downloaded = inspectApk(file),
                installedPackage = BuildConfig.APPLICATION_ID,
                installedVersionCode = BuildConfig.VERSION_CODE.toLong(),
                installedSignerSha256 = installedSignerSha256(),
            )
        }.getOrElse { it.message ?: "Could not inspect the downloaded APK" }
        if (problem != null) return InstallResult.Failed(problem)
        if (!canInstallPackages()) return InstallResult.NeedsUnknownSources
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            appContext.startActivity(intent)
            InstallResult.Launched
        }.getOrElse { InstallResult.Failed(it.message ?: "Could not start installer") }
    }

    companion object {
        const val LATEST_URL = "https://api.github.com/repos/ryanspencercouk/hoverboard/releases/latest"
        const val CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L
        private const val PREFS = "ihvbd_updates"
        private const val KEY_LAST_CHECK = "last_check_ms"
        private const val KEY_DISMISSED_TAG = "dismissed_tag"
        private const val KEY_LAST_VERSION = "last_version"
        private const val KEY_LAST_ERROR = "last_error"

        fun verifyApk(file: File) {
            require(file.exists() && file.length() > 0L) { "APK is empty" }
            file.inputStream().use { input ->
                val magic = ByteArray(2)
                val read = input.read(magic)
                require(read == 2 && magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte()) {
                    "Downloaded file is not an APK"
                }
            }
        }
    }

    private fun fetchSha256(url: String): String {
        val connection = openAllowed(url, accept = "text/plain", readTimeout = 12_000)
        try {
            val code = connection.responseCode
            if (code !in 200..299) error("Checksum HTTP $code")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return UpdateSecurity.parseSha256(body) ?: error("Checksum file is malformed")
        } finally {
            connection.disconnect()
        }
    }

    private fun openAllowed(startUrl: String, accept: String, readTimeout: Int): HttpURLConnection {
        var current = startUrl
        repeat(5) {
            if (!UpdateSecurity.isAllowedUrl(current)) error("Update download host is not allowed")
            val connection = (URL(current).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                this.readTimeout = readTimeout
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", "Hoverboard-Android/${BuildConfig.VERSION_NAME}")
                instanceFollowRedirects = false
            }
            val code = connection.responseCode
            if (code in 300..399) {
                val next = connection.getHeaderField("Location") ?: error("Redirect missing Location")
                connection.disconnect()
                current = URL(URL(current), next).toString()
            } else {
                return connection
            }
        }
        error("Too many update download redirects")
    }

    private fun inspectApk(file: File): ApkIdentity {
        val flags = if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val info = appContext.packageManager.getPackageArchiveInfo(file.absolutePath, flags)
            ?: error("Could not read the downloaded APK")
        val version = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        return ApkIdentity(
            packageName = info.packageName ?: "",
            versionCode = version,
            signerSha256 = signerSha256(info),
        )
    }

    private fun installedSignerSha256(): String {
        val flags = if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val info = appContext.packageManager.getPackageInfo(appContext.packageName, flags)
        return signerSha256(info)
    }

    private fun signerSha256(info: android.content.pm.PackageInfo): String {
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }
        val cert = signatures?.firstOrNull()?.toByteArray() ?: error("APK signing certificate is missing")
        return MessageDigest.getInstance("SHA-256").digest(cert).joinToString("") { "%02X".format(it) }
    }
}
