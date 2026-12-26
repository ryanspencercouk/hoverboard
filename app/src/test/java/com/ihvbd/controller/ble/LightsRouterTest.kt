package com.ihvbd.controller.ble

import org.junit.Assert.assertEquals
import org.junit.Test

class LightsRouterTest {
    private val jack = "AA:BB:CC:DD:EE:01"
    private val charlie = "AA:BB:CC:DD:EE:02"

    @Test
    fun bothBroadcastsToEveryConnectedBoard() {
        assertEquals(
            listOf(jack, charlie),
            LightsRouter.targets(listOf(jack, charlie), LightsRouter.BOTH),
        )
        assertEquals(
            listOf(jack, charlie),
            LightsRouter.targets(listOf(jack.lowercase(), charlie), null),
        )
    }

    @Test
    fun individualTargetSendsOnlyThatMac() {
        assertEquals(listOf(jack), LightsRouter.targets(listOf(jack, charlie), jack.lowercase()))
        assertEquals(listOf(charlie), LightsRouter.targets(listOf(jack, charlie), charlie))
    }

    @Test
    fun singleConnectedBoardIgnoresBothSelector() {
        assertEquals(listOf(jack), LightsRouter.targets(listOf(jack), LightsRouter.BOTH))
        assertEquals(emptyList<String>(), LightsRouter.targets(emptyList(), LightsRouter.BOTH))
    }
}
