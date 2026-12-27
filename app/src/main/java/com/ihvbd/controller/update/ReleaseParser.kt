package com.ihvbd.controller.update

import org.json.JSONObject

data class GithubRelease(
    val tagName: String,
    val version: String,
    val name: String,
    val body: String,
    val htmlUrl: String,
    val apkName: String?,
    val apkUrl: String?,
    val apkSize: Long,
    val sha256Url: String? = null,
)

object ReleaseParser {
    fun parse(json: String): GithubRelease {
        val root = JSONObject(json)
        val tag = root.optString("tag_name").trim()
        val assets = root.optJSONArray("assets")
        var apkName: String? = null
        var apkUrl: String? = null
        var apkSize = 0L
        var sha256Url: String? = null
        if (assets != null) {
            for (index in 0 until assets.length()) {
                val asset = assets.optJSONObject(index) ?: continue
                val name = asset.optString("name")
                if (apkName == null && name.endsWith(".apk", ignoreCase = true)) {
                    apkName = name
                    apkUrl = asset.optString("browser_download_url").ifBlank { null }
                    apkSize = asset.optLong("size")
                }
                if (name.endsWith(".apk.sha256", ignoreCase = true) || name.endsWith(".sha256", ignoreCase = true)) {
                    sha256Url = asset.optString("browser_download_url").ifBlank { null }
                }
            }
        }
        return GithubRelease(
            tagName = tag,
            version = normalizeVersion(tag),
            name = root.optString("name").ifBlank { tag },
            body = root.optString("body"),
            htmlUrl = root.optString("html_url"),
            apkName = apkName,
            apkUrl = apkUrl,
            apkSize = apkSize,
            sha256Url = sha256Url,
        )
    }

    fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    fun isNewerVersion(latest: String, current: String): Boolean {
        val left = versionParts(latest)
        val right = versionParts(current)
        for (index in 0 until 3) {
            if (left[index] != right[index]) return left[index] > right[index]
        }
        val latestSuffix = versionSuffix(latest)
        val currentSuffix = versionSuffix(current)
        return currentSuffix.isNotEmpty() && latestSuffix.isEmpty()
    }

    private fun versionParts(raw: String): IntArray {
        val core = normalizeVersion(raw).substringBefore('-').substringBefore('+')
        val bits = core.split('.')
        return IntArray(3) { index ->
            bits.getOrNull(index)?.takeWhile { it.isDigit() }?.toIntOrNull() ?: 0
        }
    }

    private fun versionSuffix(raw: String): String {
        val normalized = normalizeVersion(raw)
        val dash = normalized.indexOf('-')
        return if (dash >= 0) normalized.substring(dash + 1) else ""
    }
}
