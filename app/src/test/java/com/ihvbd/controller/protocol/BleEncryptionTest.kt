package com.ihvbd.controller.protocol

import org.junit.Assert.assertEquals
import org.junit.Test

class BleEncryptionTest {
    @Test
    fun knownVectorsMatchStockAlgorithm() {
        val vectors = mapOf(
            "000000000000" to "c000f238",
            "FFFFFFFFFFFF" to "30000c38",
            "0123456789AB" to "c08878f4",
            "AABBCCDDEEFF" to "3246e4a2",
            "1234567890AB" to "d38261fe",
            "DEADBEEFCAFE" to "e1d253a8",
            "010203040506" to "cc02fc06",
            "FEDCBA987654" to "3c8886f4",
            "A1B2C3D4E5F6" to "2c42fca6",
            "0F1E2D3C4B5A" to "b846a4e6",
        )
        vectors.forEach { (input, expected) ->
            assertEquals("vector $input", expected, BleEncryption.encryptionStringOfValue(input))
        }
    }

    @Test
    fun lowercaseAndUppercaseHexAreAccepted() {
        assertEquals(
            BleEncryption.encryptionStringOfValue("deadbeefcafe"),
            BleEncryption.encryptionStringOfValue("DEADBEEFCAFE"),
        )
    }

    @Test
    fun hashChallengePayloadUsesFirstTwelveCharacters() {
        val payload = "101112131415999"
        assertEquals(
            BleEncryption.encryptionStringOfValue("101112131415"),
            BleEncryption.hashChallengePayload(payload),
        )
    }
}
