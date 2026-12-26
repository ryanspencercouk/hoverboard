package com.ihvbd.controller.protocol

data class RgbColour(
    val red: Int,
    val green: Int,
    val blue: Int,
) {
    fun clamped(): RgbColour = RgbColour(
        red = red.coerceIn(0, 255),
        green = green.coerceIn(0, 255),
        blue = blue.coerceIn(0, 255),
    )
}

enum class LedScene(
    val label: String,
    val intervalMs: Long,
) {
    RAINBOW("Rainbow", 600L),
    POLICE("Police", 450L),
    FESTIVE("Festive", 500L),
    SUNSET("Sunset", 700L),
}

object LedScenes {
    private val sunsetPalette = listOf(
        RgbColour(255, 92, 24),
        RgbColour(255, 56, 32),
        RgbColour(232, 48, 96),
        RgbColour(168, 42, 186),
        RgbColour(112, 36, 148),
    )

    fun colourAt(scene: LedScene, step: Int): RgbColour {
        val index = step.coerceAtLeast(0)
        return when (scene) {
            LedScene.RAINBOW -> hsvToRgb(hue = (index * RAINBOW_HUE_STEP) % 360f)
            LedScene.POLICE -> if (index % 2 == 0) RgbColour(255, 0, 0) else RgbColour(0, 48, 255)
            LedScene.FESTIVE -> if (index % 2 == 0) RgbColour(255, 24, 24) else RgbColour(24, 220, 64)
            LedScene.SUNSET -> sunsetPalette[index % sunsetPalette.size]
        }
    }

    fun command(scene: LedScene, step: Int, sendBgr: Boolean): String {
        val colour = colourAt(scene, step)
        return Commands.lightsSet(
            mode = LightMode.SOLID,
            time = SCENE_SOLID_TIME,
            red = colour.red,
            green = colour.green,
            blue = colour.blue,
            sendBgr = sendBgr,
        )
    }

    fun hsvToRgb(hue: Float, saturation: Float = 1f, value: Float = 1f): RgbColour {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val chroma = v * s
        val x = chroma * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
        val m = v - chroma
        val (rp, gp, bp) = when {
            h < 60f -> Triple(chroma, x, 0f)
            h < 120f -> Triple(x, chroma, 0f)
            h < 180f -> Triple(0f, chroma, x)
            h < 240f -> Triple(0f, x, chroma)
            h < 300f -> Triple(x, 0f, chroma)
            else -> Triple(chroma, 0f, x)
        }
        return RgbColour(
            red = ((rp + m) * 255f).toInt().coerceIn(0, 255),
            green = ((gp + m) * 255f).toInt().coerceIn(0, 255),
            blue = ((bp + m) * 255f).toInt().coerceIn(0, 255),
        )
    }

    const val SCENE_SOLID_TIME = 5
    const val RAINBOW_HUE_STEP = 18f
}

class LedScenePlayer {
    var active: LedScene? = null
        private set
    var step: Int = 0
        private set

    val isRunning: Boolean
        get() = active != null

    fun start(scene: LedScene) {
        active = scene
        step = 0
    }

    fun stop() {
        active = null
        step = 0
    }

    fun nextColour(): RgbColour? {
        val scene = active ?: return null
        val colour = LedScenes.colourAt(scene, step)
        step += 1
        return colour
    }

    fun nextCommand(sendBgr: Boolean): String? {
        val scene = active ?: return null
        val command = LedScenes.command(scene, step, sendBgr)
        step += 1
        return command
    }
}
