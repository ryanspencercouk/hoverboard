package com.ihvbd.controller.protocol

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LedSceneTest {
    @Test
    fun rainbowUsesSolidA405HueCycle() {
        assertEquals(600L, LedScene.RAINBOW.intervalMs)
        assertEquals(RgbColour(255, 0, 0), LedScenes.colourAt(LedScene.RAINBOW, 0))
        val next = LedScenes.colourAt(LedScene.RAINBOW, 1)
        assertTrue(next.green > 0)
        assertEquals(
            "+PRGB=A4050000FF",
            LedScenes.command(LedScene.RAINBOW, 0, sendBgr = true),
        )
        assertEquals(
            "+PRGB=A405FF0000",
            LedScenes.command(LedScene.RAINBOW, 0, sendBgr = false),
        )
        assertTrue(LedScenes.command(LedScene.RAINBOW, 3, sendBgr = true).startsWith("+PRGB=A405"))
    }

    @Test
    fun policeFestiveAndSunsetSequences() {
        assertEquals(450L, LedScene.POLICE.intervalMs)
        assertEquals(RgbColour(255, 0, 0), LedScenes.colourAt(LedScene.POLICE, 0))
        assertEquals(RgbColour(0, 48, 255), LedScenes.colourAt(LedScene.POLICE, 1))
        assertEquals(RgbColour(255, 0, 0), LedScenes.colourAt(LedScene.POLICE, 2))

        assertEquals(RgbColour(255, 24, 24), LedScenes.colourAt(LedScene.FESTIVE, 0))
        assertEquals(RgbColour(24, 220, 64), LedScenes.colourAt(LedScene.FESTIVE, 1))

        val sunset0 = LedScenes.colourAt(LedScene.SUNSET, 0)
        val sunset3 = LedScenes.colourAt(LedScene.SUNSET, 3)
        assertTrue(sunset0.red > sunset0.blue)
        assertTrue(sunset3.blue > sunset3.green)
        assertEquals(sunset0, LedScenes.colourAt(LedScene.SUNSET, 5))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun playerStopsOnCancelAndManualOverride() = runTest {
        val player = LedScenePlayer()
        val sent = mutableListOf<String>()
        player.start(LedScene.POLICE)
        val job = launch {
            while (isActive && player.isRunning) {
                player.nextCommand(sendBgr = true)?.let(sent::add)
                delay(LedScene.POLICE.intervalMs)
            }
        }
        advanceTimeBy(1_000)
        assertTrue(sent.size >= 2)
        assertTrue(sent[0].startsWith("+PRGB=A405"))
        player.stop()
        job.cancel()
        val afterStop = sent.size
        advanceTimeBy(2_000)
        assertEquals(afterStop, sent.size)
        assertFalse(player.isRunning)
        assertEquals(null, player.nextColour())
    }
}
