package com.ihvbd.controller.protocol

object SlowDown {
    const val LABEL = "Slow Down"
    val gear: Gear = Gear.BEGINNER
    const val MAX_SPEED = 0
    const val POWER = 2
    const val STEERING = 4

    fun frames(currentGear: Gear): List<ByteArray> {
        val frames = mutableListOf<ByteArray>()
        if (currentGear != gear) {
            frames += Commands.gearDownSequence()
        }
        frames += Commands.powerIntensity(POWER)
        frames += Commands.steeringSensitivity(STEERING)
        frames += Commands.maxSpeed(MAX_SPEED)
        return frames
    }
}
