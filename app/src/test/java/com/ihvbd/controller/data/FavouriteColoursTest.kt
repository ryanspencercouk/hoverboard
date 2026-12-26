package com.ihvbd.controller.data

import com.ihvbd.controller.protocol.RgbColour
import org.junit.Assert.assertEquals
import org.junit.Test

class FavouriteColoursTest {
    @Test
    fun saveTapSlotsAndRoundTrip() {
        var colours = emptyList<RgbColour>()
        colours = FavouriteColours.save(colours, RgbColour(255, 40, 40))
        colours = FavouriteColours.save(colours, RgbColour(0, 180, 255))
        colours = FavouriteColours.save(colours, RgbColour(255, 40, 40))
        assertEquals(2, colours.size)

        colours = FavouriteColours.save(colours, RgbColour(40, 220, 90))
        colours = FavouriteColours.save(colours, RgbColour(180, 60, 255))
        colours = FavouriteColours.save(colours, RgbColour(255, 255, 255))
        assertEquals(4, colours.size)
        assertEquals(RgbColour(255, 40, 40), colours.first())
        assertEquals(RgbColour(255, 255, 255), colours.last())

        colours = FavouriteColours.replace(colours, 1, RgbColour(255, 140, 0))
        assertEquals(RgbColour(255, 140, 0), colours[1])

        val decoded = FavouriteColours.decode(FavouriteColours.encode(colours))
        assertEquals(colours, decoded)
    }
}
