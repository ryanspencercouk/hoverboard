package com.ihvbd.controller.protocol

data class BoardTelemetry(
    val batteryPercent: Int? = null,
    val speedRaw: Float? = null,
    val odometerRaw: Float? = null,
    val tripRaw: Float? = null,
    val gear: Gear? = null,
    val powerIntensity: Int? = null,
    val steeringSensitivity: Int? = null,
    val maxSpeed: Int? = null,
    val poweredOn: Boolean? = null,
    val unitsMph: Boolean? = null,
    val model: String? = null,
    val headlightOn: Boolean? = null,
    val locked: Boolean? = null,
    val cruiseOn: Boolean? = null,
    val speedLimitOn: Boolean? = null,
    val extras: Map<Int, ExtraSensor> = emptyMap(),
    val selfCheck: List<SelfCheckItem> = emptyList(),
)

sealed class BoardMessage {
    data class Text(val value: String) : BoardMessage()
    data class TelemetryFrame(val type: Int, val b2: Int, val b3: Int, val checksum: Int, val raw: ByteArray) : BoardMessage()
    data class Binary(val raw: ByteArray) : BoardMessage()
}

object TelemetryParser {
    fun parseNotification(bytes: ByteArray): List<BoardMessage> {
        if (bytes.isEmpty()) return emptyList()
        val messages = mutableListOf<BoardMessage>()
        var index = 0
        while (index < bytes.size) {
            val start = bytes[index].toInt() and 0xFF
            if (start == 0xAA) {
                val end = findFrameEnd(bytes, index)
                if (end < 0) {
                    // Truncated or malformed remainder: keep it as binary and do not
                    // apply a partial frame over the last confirmed telemetry.
                    messages += BoardMessage.Binary(bytes.copyOfRange(index, bytes.size))
                    break
                }
                val frame = bytes.copyOfRange(index, end + 1)
                if (isCompleteTelemetryFrame(frame)) {
                    messages += BoardMessage.TelemetryFrame(
                        type = frame[1].toInt() and 0xFF,
                        b2 = frame[2].toInt() and 0xFF,
                        b3 = frame[3].toInt() and 0xFF,
                        checksum = frame[4].toInt() and 0xFF,
                        raw = frame,
                    )
                } else {
                    messages += BoardMessage.Binary(frame)
                }
                index = end + 1
            } else {
                val nextAa = nextAaIndex(bytes, index)
                val slice = bytes.copyOfRange(index, nextAa)
                val text = slice.toString(Charsets.UTF_8).trim { it <= ' ' || it == '\u0000' }
                if (text.isNotEmpty()) messages += BoardMessage.Text(text)
                index = nextAa
            }
        }
        return messages
    }

    fun apply(current: BoardTelemetry, message: BoardMessage): BoardTelemetry = when (message) {
        is BoardMessage.TelemetryFrame -> applyFrame(current, message)
        is BoardMessage.Text -> applyText(current, message.value)
        is BoardMessage.Binary -> {
            val items = SelfCheckParser.parseAaA3(message.raw)
            if (items != null) current.copy(selfCheck = items) else current
        }
    }

    fun applyFrame(current: BoardTelemetry, frame: BoardMessage.TelemetryFrame): BoardTelemetry {
        return when (frame.type) {
            0xF1 -> current.copy(
                batteryPercent = frame.b2.coerceAtMost(100),
                speedRaw = frame.b3 / 10f,
            )
            0xF2 -> current.copy(odometerRaw = ((frame.b2 shl 8) or frame.b3) / 10f)
            0xF3 -> current.copy(tripRaw = ((frame.b2 shl 8) or frame.b3) / 10f)
            0xF6 -> {
                val lowB2 = frame.b2 and 0x0F
                val highB3 = (frame.b3 ushr 4) and 0x0F
                val lowB3 = frame.b3 and 0x0F
                current.copy(
                    // Stock VehicleFragment: gear comes from the high nibble of b3.
                    gear = if (highB3 < 8) Gear.BEGINNER else Gear.SPORT,
                    powerIntensity = lowB2.coerceIn(0, 6),
                    steeringSensitivity = highB3.coerceIn(1, 10),
                    maxSpeed = (lowB3 - 1).coerceIn(0, 9),
                )
            }
            0xF7 -> {
                val nibble = frame.b3 and 0x0F
                current.copy(
                    poweredOn = when (nibble) {
                        1 -> true
                        2 -> false
                        else -> current.poweredOn
                    },
                )
            }
            else -> current.copy(
                extras = current.extras + (frame.type to ExtraSensor(frame.type, frame.b2, frame.b3)),
            )
        }
    }

    fun applyText(current: BoardTelemetry, raw: String): BoardTelemetry {
        val text = raw.trim()
        val upper = text.uppercase()
        return when {
            upper.startsWith("+UNIT=") -> {
                val value = upper.removePrefix("+UNIT=").trim()
                current.copy(unitsMph = value.startsWith("1"))
            }
            upper.startsWith("MODE") -> {
                val digit = upper.getOrNull(6)?.digitToIntOrNull()
                    ?: upper.drop(4).firstOrNull { it.isDigit() }?.digitToIntOrNull()
                if (digit != null) current.copy(gear = Gear.fromLevel(digit)) else current
            }
            upper.startsWith("HLGT=") -> current.copy(headlightOn = upper.endsWith("1"))
            upper.startsWith("+LOCK=") -> current.copy(locked = upper.endsWith("1"))
            upper.startsWith("+CRZE=") -> current.copy(cruiseOn = upper.endsWith("1"))
            upper.startsWith("+SPLT=") -> current.copy(speedLimitOn = upper.endsWith("1"))
            looksLikeModel(text) -> current.copy(model = normalizeModel(text))
            else -> current
        }
    }

    fun looksLikeModel(text: String): Boolean {
        val lower = text.lowercase()
        return lower.contains("imoogoo") || lower.contains("imoog") ||
            lower.contains("moogoo") || lower.contains("ihvbd")
    }

    fun normalizeModel(text: String): String {
        val lower = text.lowercase()
        return if (lower.contains("imoogoo-ihvbd01") || lower.contains("ihvbd01")) {
            HoverUuids.MODEL_IHVBD01
        } else {
            text.trim()
        }
    }

    fun displaySpeed(raw: Float?, mph: Boolean): Float {
        val value = raw ?: 0f
        return if (mph) value * 0.62f else value
    }

    fun displayDistance(raw: Float?, mph: Boolean): Float {
        val value = raw ?: 0f
        return if (mph) value * 0.62f else value
    }

    private fun isCompleteTelemetryFrame(frame: ByteArray): Boolean {
        if (frame.size != 6) return false
        if ((frame[0].toInt() and 0xFF) != 0xAA) return false
        if ((frame[5].toInt() and 0xFF) != 0xBB) return false
        val type = frame[1].toInt() and 0xFF
        return type in 0xF0..0xFF || type == 0xC0
    }

    private fun findFrameEnd(bytes: ByteArray, start: Int): Int {
        if (start + 1 >= bytes.size) return -1
        val type = bytes[start + 1].toInt() and 0xFF
        val fixedLength = when {
            type == 0xA3 -> 10
            type in 0xF0..0xFF || type == 0xC0 -> 6
            else -> null
        }
        if (fixedLength != null) {
            val end = start + fixedLength - 1
            if (end >= bytes.size) return -1
            return if ((bytes[end].toInt() and 0xFF) == 0xBB) end else -1
        }
        for (i in start + 1 until bytes.size) {
            if ((bytes[i].toInt() and 0xFF) == 0xBB) return i
        }
        return -1
    }

    private fun nextAaIndex(bytes: ByteArray, start: Int): Int {
        for (i in start until bytes.size) {
            if ((bytes[i].toInt() and 0xFF) == 0xAA) return i
        }
        return bytes.size
    }
}
