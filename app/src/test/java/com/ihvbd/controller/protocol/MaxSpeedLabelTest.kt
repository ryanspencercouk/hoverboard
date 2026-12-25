package com.ihvbd.controller.protocol

import com.ihvbd.controller.ui.maxSpeedLabel
import org.junit.Assert.assertEquals
import org.junit.Test

class MaxSpeedLabelTest {
    @Test
    fun mapsSeekbarToKmhAndMph() {
        assertEquals("6 km/h", maxSpeedLabel(0, mph = false))
        assertEquals("15 km/h", maxSpeedLabel(9, mph = false))
        assertEquals("4 mph", maxSpeedLabel(0, mph = true))
        assertEquals("9 mph", maxSpeedLabel(9, mph = true))
    }
}
