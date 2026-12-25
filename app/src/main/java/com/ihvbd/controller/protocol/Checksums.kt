package com.ihvbd.controller.protocol

object Checksums {
    /**
     * Zero-bit count used by gear, standby, and tuning frames.
     * Counts `0` bits across the payload hex digits, excluding `AA`/`BB`.
     */
    fun zeroBitCount(payload: ByteArray): Int {
        var zeros = 0
        for (byte in payload) {
            val value = byte.toInt() and 0xFF
            zeros += Integer.bitCount(value.inv() and 0xFF)
        }
        return zeros
    }

    fun zeroBitCountHex(payloadHex: String): Int {
        val clean = payloadHex.replace(" ", "")
        require(clean.length % 2 == 0) { "Payload hex must have even length" }
        val bytes = ByteArray(clean.length / 2) { index ->
            clean.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
        return zeroBitCount(bytes)
    }

    /** XOR of every byte from `AA` up to (but not including) the checksum. */
    fun xorIncludingAa(bytesFromAaUntilChecksum: ByteArray): Int {
        var xor = 0
        for (byte in bytesFromAaUntilChecksum) {
            xor = xor xor (byte.toInt() and 0xFF)
        }
        return xor and 0xFF
    }
}
