package com.ihvbd.controller.update

import java.io.File
import java.net.URI
import java.security.MessageDigest

object UpdateSecurity {
    val ALLOWED_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "api.github.com",
    )

    fun isAllowedUrl(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val uri = runCatching { URI(raw) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        return host in ALLOWED_HOSTS
    }

    fun parseSha256(text: String): String? {
        val token = text.trim().lineSequence().firstOrNull()?.trim()?.split(Regex("\\s+"))?.firstOrNull()
            ?: return null
        val hex = token.lowercase()
        return hex.takeIf { it.matches(Regex("[0-9a-f]{64}")) }
    }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun checksumMatches(file: File, expectedHex: String): Boolean {
        val expected = parseSha256(expectedHex) ?: return false
        return sha256Hex(file).equals(expected, ignoreCase = true)
    }
}

data class ApkIdentity(
    val packageName: String,
    val versionCode: Long,
    val signerSha256: String,
)

object ApkVerifier {
    fun validate(
        downloaded: ApkIdentity,
        installedPackage: String,
        installedVersionCode: Long,
        installedSignerSha256: String,
    ): String? {
        if (downloaded.packageName != installedPackage) {
            return "Downloaded APK package does not match Hoverboard"
        }
        if (downloaded.versionCode <= installedVersionCode) {
            return "Downloaded APK is not newer than the installed app"
        }
        if (!downloaded.signerSha256.equals(installedSignerSha256, ignoreCase = true)) {
            return "Downloaded APK signing certificate does not match this install"
        }
        return null
    }
}
