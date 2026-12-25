package com.ihvbd.controller.protocol

object Commands {
    const val GEAR_FRAME_SPACING_MS = 200L

    fun code(password: String): String = "CODE=$password"

    fun getDevId(): String = "GETDEVID"

    fun unitQuery(): String = "+UNIT=?"

    fun unitSet(mph: Boolean): String = if (mph) "+UNIT=1" else "+UNIT=0"

    fun rename(name: String): String = "SN+$name"

    fun changeBoardPassword(password: String): String = "SC+$password"

    fun lightsQuery(): String = "+PRGB=?"

    fun lightsOff(): String = "+PRGB=AE"

    fun lightsSet(
        mode: LightMode,
        time: Int,
        red: Int,
        green: Int,
        blue: Int,
        sendBgr: Boolean,
    ): String {
        if (mode == LightMode.OFF) return lightsOff()
        val clampedTime = time.coerceIn(0, 99).toString().padStart(2, '0')
        val r = red.coerceIn(0, 255)
        val g = green.coerceIn(0, 255)
        val b = blue.coerceIn(0, 255)
        val colour = if (sendBgr) {
            "%02X%02X%02X".format(b, g, r)
        } else {
            "%02X%02X%02X".format(r, g, b)
        }
        return "+PRGB=${mode.code}$clampedTime$colour"
    }

    fun utf8(command: String): ByteArray = command.toByteArray(Charsets.UTF_8)

    fun standby(on: Boolean): ByteArray = zeroBitFrame(0x0F, if (on) 0x01 else 0x00)

    fun powerIntensity(level: Int): ByteArray = zeroBitFrame(0x5F, level.coerceIn(0, 6))

    fun maxSpeed(seekbar: Int): ByteArray = zeroBitFrame(0x6F, seekbar.coerceIn(0, 9) + 6)

    fun steeringSensitivity(level: Int): ByteArray = zeroBitFrame(0x7F, level.coerceIn(0, 10))

    fun selfCheck(start: Boolean): ByteArray = zeroBitFrame(0x8F, if (start) 0x01 else 0x00)

    fun gearUpSequence(): List<ByteArray> = listOf(
        hexFrame("AA5F0608BB"),
        hexFrame("AA7F0907BB"),
        hexFrame("AA6F0F06BB"),
    )

    fun gearDownSequence(): List<ByteArray> = listOf(
        hexFrame("AA5F0608BB"),
        hexFrame("AA7F0607BB"),
        hexFrame("AA6F0F06BB"),
    )

    fun unitBinary(mph: Boolean): ByteArray = xorFrame(byteArrayOf(0x19, 0x06, if (mph) 0x01 else 0x00))

    fun lockPasswordEnter(password: String): ByteArray {
        require(password.length == 6) { "Lock password must be 6 characters" }
        val payload = byteArrayOf(0x16, 0x0B) + password.toByteArray(Charsets.US_ASCII)
        return xorFrame(payload)
    }

    fun lockPasswordChange(oldPassword: String, newPassword: String): ByteArray {
        require(oldPassword.length == 6 && newPassword.length == 6) {
            "Lock passwords must be 6 characters"
        }
        val payload = byteArrayOf(0x17, 0x11) +
            oldPassword.toByteArray(Charsets.US_ASCII) +
            newPassword.toByteArray(Charsets.US_ASCII)
        return xorFrame(payload)
    }

    fun zeroBitFrame(type: Int, value: Int): ByteArray {
        val payload = byteArrayOf(type.toByte(), value.toByte())
        val checksum = Checksums.zeroBitCount(payload)
        return byteArrayOf(0xAA.toByte(), type.toByte(), value.toByte(), checksum.toByte(), 0xBB.toByte())
    }

    fun xorFrame(payloadAfterAa: ByteArray): ByteArray {
        val withoutChecksum = byteArrayOf(0xAA.toByte()) + payloadAfterAa
        val checksum = Checksums.xorIncludingAa(withoutChecksum)
        return withoutChecksum + checksum.toByte() + 0xBB.toByte()
    }

    fun toHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02X".format(it.toInt() and 0xFF) }

    fun hexFrame(hex: String): ByteArray {
        val clean = hex.replace(" ", "")
        return ByteArray(clean.length / 2) { index ->
            clean.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }
}

enum class LightMode(val code: String, val label: String, val defaultTime: Int) {
    SOLID("A4", "Solid", 5),
    RANDOM("A2", "Random", 5),
    STROBE("A3", "Strobe", 1),
    MUSIC("A9", "Music", 5),
    OFF("AE", "Off", 0),
}

enum class Gear(val level: Int, val label: String) {
    BEGINNER(1, "Beginner"),
    SPORT(2, "Sport"),
    ;

    companion object {
        fun fromLevel(level: Int): Gear = if (level >= 2) SPORT else BEGINNER
    }
}
