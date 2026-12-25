package com.ihvbd.controller.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TelemetryTest {
    @Test
    fun parseF1BatteryAndSpeed() {
        val frame = Commands.hexFrame("AAF1646400BB")
        val messages = TelemetryParser.parseNotification(frame)
        val telemetry = messages.fold(BoardTelemetry()) { acc, msg -> TelemetryParser.apply(acc, msg) }
        assertEquals(100, telemetry.batteryPercent)
        assertEquals(10.0f, telemetry.speedRaw)
    }

    @Test
    fun parseF1CapsBatteryAt100() {
        val frame = byteArrayOf(0xAA.toByte(), 0xF1.toByte(), 0x7F, 0x32, 0x00, 0xBB.toByte())
        val telemetry = TelemetryParser.parseNotification(frame)
            .fold(BoardTelemetry()) { acc, msg -> TelemetryParser.apply(acc, msg) }
        assertEquals(100, telemetry.batteryPercent)
        assertEquals(5.0f, telemetry.speedRaw)
    }

    @Test
    fun parseF2OdometerAndF3Trip() {
        val odo = TelemetryParser.parseNotification(Commands.hexFrame("AAF2012C00BB"))
            .fold(BoardTelemetry()) { acc, msg -> TelemetryParser.apply(acc, msg) }
        assertEquals(30.0f, odo.odometerRaw)

        val trip = TelemetryParser.parseNotification(Commands.hexFrame("AAF3006400BB"))
            .fold(BoardTelemetry()) { acc, msg -> TelemetryParser.apply(acc, msg) }
        assertEquals(10.0f, trip.tripRaw)
    }

    @Test
    fun parseF6GearAndTuning() {
        // Beginner: b2=0x06 power 6; b3=0x6F high nibble 6 (<8) gear 1, steering 6, max speed 15-1=14 clamped to 9
        val beginner = byteArrayOf(0xAA.toByte(), 0xF6.toByte(), 0x06, 0x6F, 0x00, 0xBB.toByte())
        val beginnerTel = TelemetryParser.parseNotification(beginner)
            .fold(BoardTelemetry()) { acc, msg -> TelemetryParser.apply(acc, msg) }
        assertEquals(Gear.BEGINNER, beginnerTel.gear)
        assertEquals(6, beginnerTel.powerIntensity)
        assertEquals(6, beginnerTel.steeringSensitivity)
        assertEquals(9, beginnerTel.maxSpeed)

        // Sport: b2=0x06 power 6; b3=0x9F high nibble 9 (>=8) gear 2, steering 9, max speed 15-1 clamped to 9
        val sport = byteArrayOf(0xAA.toByte(), 0xF6.toByte(), 0x06, 0x9F.toByte(), 0x00, 0xBB.toByte())
        val sportTel = TelemetryParser.parseNotification(sport)
            .fold(BoardTelemetry()) { acc, msg -> TelemetryParser.apply(acc, msg) }
        assertEquals(Gear.SPORT, sportTel.gear)
        assertEquals(6, sportTel.powerIntensity)
        assertEquals(9, sportTel.steeringSensitivity)
        assertEquals(9, sportTel.maxSpeed)

        // Same power nibble must not force Beginner: low nibble of b2 is 0..6 and always < 8.
        val mixed = byteArrayOf(0xAA.toByte(), 0xF6.toByte(), 0x03, 0x75, 0x00, 0xBB.toByte())
        val mixedTel = TelemetryParser.parseNotification(mixed)
            .fold(BoardTelemetry()) { acc, msg -> TelemetryParser.apply(acc, msg) }
        assertEquals(Gear.BEGINNER, mixedTel.gear)
        assertEquals(3, mixedTel.powerIntensity)
        assertEquals(7, mixedTel.steeringSensitivity)
        assertEquals(4, mixedTel.maxSpeed)

        // Live board frame from hardware: power=6, steering=10 → Sport, maxSpeed=7-1=6
        val live = Commands.hexFrame("AAF606A70BBB")
        val liveTel = TelemetryParser.parseNotification(live)
            .fold(BoardTelemetry()) { acc, msg -> TelemetryParser.apply(acc, msg) }
        assertEquals(Gear.SPORT, liveTel.gear)
        assertEquals(6, liveTel.powerIntensity)
        assertEquals(10, liveTel.steeringSensitivity)
        assertEquals(6, liveTel.maxSpeed)
    }

    @Test
    fun parseF7PowerState() {
        val on = TelemetryParser.parseNotification(byteArrayOf(0xAA.toByte(), 0xF7.toByte(), 0x00, 0x01, 0x00, 0xBB.toByte()))
            .fold(BoardTelemetry()) { acc, msg -> TelemetryParser.apply(acc, msg) }
        assertEquals(true, on.poweredOn)

        val off = TelemetryParser.parseNotification(byteArrayOf(0xAA.toByte(), 0xF7.toByte(), 0x00, 0x02, 0x00, 0xBB.toByte()))
            .fold(BoardTelemetry()) { acc, msg -> TelemetryParser.apply(acc, msg) }
        assertEquals(false, off.poweredOn)
    }

    @Test
    fun parseAsciiStatusAndModel() {
        var telemetry = BoardTelemetry()
        telemetry = TelemetryParser.apply(telemetry, BoardMessage.Text("+UNIT=1"))
        assertEquals(true, telemetry.unitsMph)
        telemetry = TelemetryParser.apply(telemetry, BoardMessage.Text("MODE  2"))
        assertEquals(Gear.SPORT, telemetry.gear)
        telemetry = TelemetryParser.apply(telemetry, BoardMessage.Text("imoogoo-ihvbd01"))
        assertEquals("ihvbd01", telemetry.model)
        telemetry = TelemetryParser.apply(telemetry, BoardMessage.Text("HLGT=1"))
        assertEquals(true, telemetry.headlightOn)
    }

    @Test
    fun mphDisplayUsesStockFactor() {
        assertEquals(6.2f, TelemetryParser.displaySpeed(10f, mph = true), 0.001f)
        assertEquals(10f, TelemetryParser.displaySpeed(10f, mph = false), 0.001f)
        assertEquals(6.2f, TelemetryParser.displayDistance(10f, mph = true), 0.001f)
    }

    @Test
    fun mixedAsciiAndBinaryNotification() {
        val payload = "CODE_OK".toByteArray() + Commands.hexFrame("AAF1640A00BB")
        val messages = TelemetryParser.parseNotification(payload)
        assertTrue(messages.any { it is BoardMessage.Text && it.value.contains("CODE_OK") })
        assertTrue(messages.any { it is BoardMessage.TelemetryFrame && it.type == 0xF1 })
    }
}
