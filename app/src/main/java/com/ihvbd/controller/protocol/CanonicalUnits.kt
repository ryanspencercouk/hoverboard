package com.ihvbd.controller.protocol

object CanonicalUnits {
    const val MPH_PER_KMH = 0.62f

    fun speedKmh(raw: Float?): Float = raw ?: 0f

    fun distanceKm(raw: Float?): Float = raw ?: 0f

    fun displaySpeed(kmh: Float?, mph: Boolean): Float {
        val value = speedKmh(kmh)
        return if (mph) value * MPH_PER_KMH else value
    }

    fun displayDistance(km: Float?, mph: Boolean): Float {
        val value = distanceKm(km)
        return if (mph) value * MPH_PER_KMH else value
    }

    fun fasterKmh(left: Float, right: Float): Float = maxOf(left, right)
}
