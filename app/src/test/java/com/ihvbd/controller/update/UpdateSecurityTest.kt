package com.ihvbd.controller.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpdateSecurityTest {
    @Test
    fun allowlistsHttpsGithubHostsOnly() {
        assertTrue(UpdateSecurity.isAllowedUrl("https://github.com/ryanspencercouk/hoverboard/releases/download/v1.6.0/Hoverboard-1.6.0.apk"))
        assertTrue(UpdateSecurity.isAllowedUrl("https://objects.githubusercontent.com/foo"))
        assertTrue(UpdateSecurity.isAllowedUrl("https://release-assets.githubusercontent.com/foo"))
        assertFalse(UpdateSecurity.isAllowedUrl("http://github.com/foo"))
        assertFalse(UpdateSecurity.isAllowedUrl("https://evil.example/Hoverboard-1.6.0.apk"))
        assertFalse(UpdateSecurity.isAllowedUrl(null))
    }

    @Test
    fun parsesAndVerifiesSha256() {
        val file = File.createTempFile("hoverboard", ".apk")
        file.writeText("apk-bytes")
        val digest = UpdateSecurity.sha256Hex(file)
        assertEquals(digest, UpdateSecurity.parseSha256("$digest  Hoverboard-1.6.0.apk"))
        assertTrue(UpdateSecurity.checksumMatches(file, digest))
        assertFalse(UpdateSecurity.checksumMatches(file, "00".repeat(32)))
        assertNull(UpdateSecurity.parseSha256("not-a-hash"))
        file.delete()
    }

    @Test
    fun apkVerifierBlocksWrongPackageDowngradeAndSignerMismatch() {
        val installed = "com.ihvbd.controller"
        val signer = "AA".repeat(32)
        assertNull(
            ApkVerifier.validate(
                ApkIdentity(installed, 14, signer),
                installed,
                13,
                signer,
            ),
        )
        assertEquals(
            "Downloaded APK package does not match Hoverboard",
            ApkVerifier.validate(ApkIdentity("com.other", 14, signer), installed, 13, signer),
        )
        assertEquals(
            "Downloaded APK is not newer than the installed app",
            ApkVerifier.validate(ApkIdentity(installed, 13, signer), installed, 13, signer),
        )
        assertEquals(
            "Downloaded APK signing certificate does not match this install",
            ApkVerifier.validate(ApkIdentity(installed, 14, "BB".repeat(32)), installed, 13, signer),
        )
    }
}
