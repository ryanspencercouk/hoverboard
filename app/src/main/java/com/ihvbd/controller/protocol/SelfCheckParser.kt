package com.ihvbd.controller.protocol

data class SelfCheckItem(
    val name: String,
    val ok: Boolean,
)

object SelfCheckParser {
    val V1_COMPONENTS = listOf(
        "Brake",
        "Hall sensor",
        "Controller",
        "Motor phase",
        "Battery",
        "Accelerator",
        "Communication",
        "Battery temp protection",
        "Battery temp alert",
    )

    fun parseAaA3(frame: ByteArray): List<SelfCheckItem>? {
        if (frame.size != 10) return null
        if ((frame[0].toInt() and 0xFF) != 0xAA) return null
        if ((frame[9].toInt() and 0xFF) != 0xBB) return null
        if ((frame[1].toInt() and 0xFF) != 0xA3) return null
        val b3 = frame[3].toInt() and 0xFF
        val b6 = frame[6].toInt() and 0xFF
        val bits = binary8(b3).substring(1, 8) + binary8(b6).substring(6, 8)
        return V1_COMPONENTS.mapIndexed { index, name ->
            SelfCheckItem(name = name, ok = bits.getOrNull(index) != '1')
        }
    }

    fun binary8(value: Int): String = (value and 0xFF).toString(2).padStart(8, '0')
}
