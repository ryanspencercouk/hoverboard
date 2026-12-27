package com.ihvbd.controller.protocol

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PinHasher {
    const val PREFIX = "v2"
    private const val SALT_BYTES = 16
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256

    fun hash(pin: String, salt: ByteArray = randomSalt()): String {
        val digest = pbkdf2(pin, salt)
        return listOf(PREFIX, encode(salt), encode(digest)).joinToString("$")
    }

    fun matches(pin: String, stored: String): Boolean {
        val parts = stored.split('$')
        if (parts.size != 3 || parts[0] != PREFIX) return false
        val salt = decode(parts[1]) ?: return false
        val expected = decode(parts[2]) ?: return false
        return pbkdf2(pin, salt).contentEquals(expected)
    }

    fun isSaltedHash(stored: String): Boolean = stored.startsWith("$PREFIX$")

    private fun pbkdf2(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun randomSalt(): ByteArray = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }

    private fun encode(bytes: ByteArray): String = Base64.getEncoder().withoutPadding().encodeToString(bytes)

    private fun decode(value: String): ByteArray? = runCatching { Base64.getDecoder().decode(value) }.getOrNull()
}
