package com.ihvbd.controller.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseParserTest {
    @Test
    fun comparesSemverAndOptionalSuffixes() {
        assertTrue(ReleaseParser.isNewerVersion("1.5.0", "1.4.0"))
        assertTrue(ReleaseParser.isNewerVersion("v1.5.0", "1.4.9"))
        assertTrue(ReleaseParser.isNewerVersion("2.0.0", "1.9.9"))
        assertFalse(ReleaseParser.isNewerVersion("1.4.0", "1.4.0"))
        assertFalse(ReleaseParser.isNewerVersion("1.4.0", "1.5.0"))
        assertTrue(ReleaseParser.isNewerVersion("1.5.0", "1.5.0-rc1"))
        assertFalse(ReleaseParser.isNewerVersion("1.5.0-rc1", "1.5.0"))
        assertFalse(ReleaseParser.isNewerVersion("1.5.0-beta", "1.5.0-rc1"))
        assertEquals("1.5.0", ReleaseParser.normalizeVersion("v1.5.0"))
    }

    @Test
    fun parsesLatestReleaseJsonAndFirstApkAsset() {
        val json = """
            {
              "tag_name": "v1.5.0",
              "name": "Hoverboard 1.5.0",
              "body": "In-app updater",
              "html_url": "https://github.com/ryanspencercouk/hoverboard/releases/tag/v1.5.0",
              "assets": [
                {"name": "notes.txt", "browser_download_url": "https://example.com/notes.txt", "size": 12},
                {"name": "Hoverboard-1.5.0.apk", "browser_download_url": "https://example.com/Hoverboard-1.5.0.apk", "size": 1234},
                {"name": "Hoverboard-1.5.0.apk.sha256", "browser_download_url": "https://example.com/Hoverboard-1.5.0.apk.sha256", "size": 90}
              ]
            }
        """.trimIndent()
        val release = ReleaseParser.parse(json)
        assertEquals("v1.5.0", release.tagName)
        assertEquals("1.5.0", release.version)
        assertEquals("Hoverboard 1.5.0", release.name)
        assertEquals("In-app updater", release.body)
        assertEquals("https://github.com/ryanspencercouk/hoverboard/releases/tag/v1.5.0", release.htmlUrl)
        assertEquals("Hoverboard-1.5.0.apk", release.apkName)
        assertEquals("https://example.com/Hoverboard-1.5.0.apk", release.apkUrl)
        assertEquals(1234L, release.apkSize)
        assertEquals("https://example.com/Hoverboard-1.5.0.apk.sha256", release.sha256Url)
        assertTrue(ReleaseParser.isNewerVersion(release.version, "1.4.0"))
    }
}
