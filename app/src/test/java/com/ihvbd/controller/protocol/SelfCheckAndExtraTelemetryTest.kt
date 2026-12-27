package com.ihvbd.controller.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfCheckAndExtraTelemetryTest {
    @Test
    fun aaA3AllZeroIsOk() {
        val frame = Commands.hexFrame("AAA300000000000000BB")
        val items = SelfCheckParser.parseAaA3(frame)!!
        assertEquals(SelfCheckParser.V1_COMPONENTS, items.map { it.name })
        assertTrue(items.all { it.ok })
    }

    @Test
    fun aaA3FaultBitsMatchStockV1Layout() {
        // b3=0x40 -> binary 01000000, substring(1,8)=1000000 so Brake is Fault.
        val brake = Commands.hexFrame("AAA300400000000000BB")
        val brakeItems = SelfCheckParser.parseAaA3(brake)!!
        assertFalse(brakeItems[0].ok)
        assertTrue(brakeItems.drop(1).all { it.ok })

        // b6=0x01 -> binary 00000001, substring(6,8)=01 so Battery temp alert is Fault.
        val tempAlert = Commands.hexFrame("AAA300000000010000BB")
        val tempItems = SelfCheckParser.parseAaA3(tempAlert)!!
        assertTrue(tempItems.dropLast(1).all { it.ok })
        assertFalse(tempItems.last().ok)
        assertEquals("Battery temp alert", tempItems.last().name)
    }

    @Test
    fun parserAppliesAaA3IntoTelemetry() {
        val frame = Commands.hexFrame("AAA300400000000000BB")
        val telemetry = TelemetryParser.parseNotification(frame)
            .fold(BoardTelemetry()) { acc, msg -> TelemetryParser.apply(acc, msg) }
        assertEquals(9, telemetry.selfCheck.size)
        assertFalse(telemetry.selfCheck.first().ok)
        assertNull(SelfCheckParser.parseAaA3(Commands.hexFrame("AAF1646400BB")))
    }

    @Test
    fun parserKeepsAaA3IntactWhenPayloadContainsDelimiter() {
        val frame = Commands.hexFrame("AAA300BB00000000BBBB")
        val messages = TelemetryParser.parseNotification(frame)
        assertEquals(1, messages.size)
        val binary = messages.single() as BoardMessage.Binary
        assertEquals(10, binary.raw.size)
        val telemetry = TelemetryParser.apply(BoardTelemetry(), binary)
        assertEquals(9, telemetry.selfCheck.size)
    }

    @Test
    fun extraFramesDecodeAsDecimalBytesAndU16() {
        var telemetry = BoardTelemetry()
        listOf("AAF4010200BB", "AAF50A1400BB", "AAFA112200BB", "AAC0334400BB").forEach { hex ->
            telemetry = TelemetryParser.parseNotification(Commands.hexFrame(hex))
                .fold(telemetry) { acc, msg -> TelemetryParser.apply(acc, msg) }
        }
        assertEquals(ExtraSensor(0xF4, 1, 2), telemetry.extras[0xF4])
        assertEquals(0x0A14, telemetry.extras[0xF5]!!.u16)
        assertEquals(0x1122, telemetry.extras[0xFA]!!.u16)
        assertEquals(0x3344, telemetry.extras[0xC0]!!.u16)

        val lines = TelemetryDecoder.summary(
            telemetry.copy(batteryPercent = 18, speedRaw = 0f, gear = Gear.SPORT, powerIntensity = 6, steeringSensitivity = 10, maxSpeed = 6, poweredOn = true),
            mph = false,
        )
        assertTrue(lines.any { it.startsWith("F1 Battery/Speed: 18%") })
        assertTrue(lines.any { it.contains("Extra 0xF4 (unverified): b2=1 b3=2 u16=258") })
        assertTrue(lines.any { it.contains("Extra 0xC0 (unverified)") })
    }
}
