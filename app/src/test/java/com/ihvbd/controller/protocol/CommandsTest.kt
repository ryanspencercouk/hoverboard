package com.ihvbd.controller.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class CommandsTest {
    @Test
    fun zeroBitChecksumMatchesStockFrames() {
        assertEquals(0x0B, Checksums.zeroBitCountHex("0F01"))
        assertEquals(0x0C, Checksums.zeroBitCountHex("0F00"))
        assertEquals(0x08, Checksums.zeroBitCountHex("5F06"))
        assertEquals(0x07, Checksums.zeroBitCountHex("7F09"))
        assertEquals(0x06, Checksums.zeroBitCountHex("6F0F"))
        assertEquals(0x0A, Checksums.zeroBitCountHex("8F01"))
        assertEquals(0x0B, Checksums.zeroBitCountHex("8F00"))
    }

    @Test
    fun xorChecksumIncludesAa() {
        assertEquals(0xB5, Checksums.xorIncludingAa(byteArrayOf(0xAA.toByte(), 0x19, 0x06, 0x00)))
        assertEquals(0xB4, Checksums.xorIncludingAa(byteArrayOf(0xAA.toByte(), 0x19, 0x06, 0x01)))
    }

    @Test
    fun standbyAndSelfCheckFrames() {
        assertEquals("AA0F010BBB", Commands.toHex(Commands.standby(true)))
        assertEquals("AA0F000CBB", Commands.toHex(Commands.standby(false)))
        assertEquals("AA8F010ABB", Commands.toHex(Commands.selfCheck(true)))
        assertEquals("AA8F000BBB", Commands.toHex(Commands.selfCheck(false)))
    }

    @Test
    fun tuningFramesUseZeroBitChecksum() {
        assertEquals("AA5F000ABB", Commands.toHex(Commands.powerIntensity(0)))
        assertEquals("AA5F0608BB", Commands.toHex(Commands.powerIntensity(6)))
        assertEquals("AA6F0608BB", Commands.toHex(Commands.maxSpeed(0)))
        assertEquals("AA6F0F06BB", Commands.toHex(Commands.maxSpeed(9)))
        assertEquals("AA7F0009BB", Commands.toHex(Commands.steeringSensitivity(0)))
        assertEquals("AA7F0A07BB", Commands.toHex(Commands.steeringSensitivity(10)))
    }

    @Test
    fun gearSequencesMatchStock() {
        assertEquals(
            listOf("AA5F0608BB", "AA7F0907BB", "AA6F0F06BB"),
            Commands.gearUpSequence().map(Commands::toHex),
        )
        assertEquals(
            listOf("AA5F0608BB", "AA7F0607BB", "AA6F0F06BB"),
            Commands.gearDownSequence().map(Commands::toHex),
        )
    }

    @Test
    fun unitAndLockFramesUseXorChecksum() {
        assertEquals("AA190600B5BB", Commands.toHex(Commands.unitBinary(false)))
        assertEquals("AA190601B4BB", Commands.toHex(Commands.unitBinary(true)))

        val enter = Commands.lockPasswordEnter("123456")
        assertEquals(0xAA, enter[0].toInt() and 0xFF)
        assertEquals(0x16, enter[1].toInt() and 0xFF)
        assertEquals(0x0B, enter[2].toInt() and 0xFF)
        assertEquals("123456", enter.copyOfRange(3, 9).toString(Charsets.US_ASCII))
        assertEquals(Checksums.xorIncludingAa(enter.copyOfRange(0, enter.size - 2)), enter[enter.size - 2].toInt() and 0xFF)
        assertEquals(0xBB, enter.last().toInt() and 0xFF)

        val change = Commands.lockPasswordChange("123456", "654321")
        assertEquals(0x17, change[1].toInt() and 0xFF)
        assertEquals(0x11, change[2].toInt() and 0xFF)
        assertEquals("123456654321", change.copyOfRange(3, 15).toString(Charsets.US_ASCII))
        assertEquals(
            Checksums.xorIncludingAa(change.copyOfRange(0, change.size - 2)),
            change[change.size - 2].toInt() and 0xFF,
        )
    }

    @Test
    fun textCommands() {
        assertEquals("CODE=000000", Commands.code("000000"))
        assertEquals("GETDEVID", Commands.getDevId())
        assertEquals("+UNIT=?", Commands.unitQuery())
        assertEquals("+UNIT=0", Commands.unitSet(false))
        assertEquals("+UNIT=1", Commands.unitSet(true))
        assertEquals("SN+MyBoard", Commands.rename("MyBoard"))
        assertEquals("SC+123456", Commands.changeBoardPassword("123456"))
        assertEquals("+PRGB=?", Commands.lightsQuery())
        assertEquals("+PRGB=AE", Commands.lightsOff())
        assertEquals("+PRGB=AE", Commands.lightsSet(LightMode.OFF, 5, 1, 2, 3, sendBgr = true))
    }

    @Test
    fun lightColourByteOrder() {
        assertEquals(
            "+PRGB=A405FF8000",
            Commands.lightsSet(LightMode.SOLID, 5, red = 255, green = 128, blue = 0, sendBgr = false),
        )
        assertEquals(
            "+PRGB=A4050080FF",
            Commands.lightsSet(LightMode.SOLID, 5, red = 255, green = 128, blue = 0, sendBgr = true),
        )
        assertEquals(
            "+PRGB=A301112233",
            Commands.lightsSet(LightMode.STROBE, 1, red = 0x33, green = 0x22, blue = 0x11, sendBgr = true),
        )
        assertEquals(
            "+PRGB=A205AABBCC",
            Commands.lightsSet(LightMode.RANDOM, 5, red = 0xAA, green = 0xBB, blue = 0xCC, sendBgr = false),
        )
        assertEquals(
            "+PRGB=A905010203",
            Commands.lightsSet(LightMode.MUSIC, 5, red = 1, green = 2, blue = 3, sendBgr = false),
        )
    }

    @Test
    fun utf8Encoding() {
        assertArrayEquals("CODE=000000".toByteArray(Charsets.UTF_8), Commands.utf8(Commands.code("000000")))
    }
}
