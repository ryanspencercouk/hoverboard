package com.ihvbd.controller.data

import com.ihvbd.controller.protocol.RgbColour

object FavouriteColours {
    const val MAX = 4

    fun encode(colours: List<RgbColour>): String =
        colours.take(MAX).joinToString(";") { colour ->
            val clamped = colour.clamped()
            "${clamped.red},${clamped.green},${clamped.blue}"
        }

    fun decode(raw: String?): List<RgbColour> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(';').mapNotNull { token ->
            val parts = token.split(',')
            if (parts.size != 3) return@mapNotNull null
            val red = parts[0].toIntOrNull() ?: return@mapNotNull null
            val green = parts[1].toIntOrNull() ?: return@mapNotNull null
            val blue = parts[2].toIntOrNull() ?: return@mapNotNull null
            RgbColour(red, green, blue).clamped()
        }.take(MAX)
    }

    fun save(current: List<RgbColour>, colour: RgbColour): List<RgbColour> {
        val next = colour.clamped()
        val withoutDuplicate = current.filterNot { it.clamped() == next }
        return if (withoutDuplicate.size < MAX) {
            withoutDuplicate + next
        } else {
            withoutDuplicate.drop(1) + next
        }
    }

    fun replace(current: List<RgbColour>, index: Int, colour: RgbColour): List<RgbColour> {
        if (index !in current.indices) return save(current, colour)
        return current.toMutableList().also { it[index] = colour.clamped() }.take(MAX)
    }
}
