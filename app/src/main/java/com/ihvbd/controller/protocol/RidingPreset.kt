package com.ihvbd.controller.protocol

enum class RidingPreset(
    val label: String,
    val gear: Gear,
    val maxSpeed: Int,
    val power: Int,
    val steering: Int,
) {
    INDOOR("Indoor", Gear.BEGINNER, 0, 2, 4),
    BALANCED("Balanced", Gear.SPORT, 4, 4, 8),
    OUTDOOR("Outdoor", Gear.SPORT, 9, 6, 9),
    ;

    fun frames(currentGear: Gear): List<ByteArray> {
        val frames = mutableListOf<ByteArray>()
        if (currentGear != gear) {
            frames += if (gear == Gear.SPORT) Commands.gearUpSequence() else Commands.gearDownSequence()
        }
        frames += Commands.powerIntensity(power)
        frames += Commands.steeringSensitivity(steering)
        frames += Commands.maxSpeed(maxSpeed)
        return frames
    }
}
