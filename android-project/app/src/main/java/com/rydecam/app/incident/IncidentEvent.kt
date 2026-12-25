package com.rydecam.app.incident

data class IncidentEvent(
    val id: Long = 0,
    val timestampMillis: Long = System.currentTimeMillis(),
    val triggerSource: TriggerSource,
    val peakGForce: Double,
    val speedKmh: Double? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val preEventSeconds: Int = 60,
    val postEventSeconds: Int = 30
)

enum class TriggerSource {
    G_SENSOR,
    HARD_BRAKE,
    MANUAL_USER
}

enum class SensitivityLevel(val thresholdG: Float) {
    LOW(3.2f),      // Heavy impacts only
    MEDIUM(2.4f),   // Standard collision
    HIGH(1.5f)      // Firm road shocks and potholes
}

data class SensorReading(
    val timestampMillis: Long,
    val x: Float,
    val y: Float,
    val z: Float,
    val totalG: Float
)
