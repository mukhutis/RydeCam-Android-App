package com.rydecam.app.theme

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

enum class SolarCycleStatus {
    NORMAL,
    POLAR_DAY,
    POLAR_NIGHT,
    FALLBACK_SCHEDULE
}

data class SolarDaySchedule(
    val localDate: LocalDate,
    val zoneId: ZoneId,
    val sunriseInstant: Instant?,
    val sunsetInstant: Instant?,
    val status: SolarCycleStatus
) {
    /**
     * Returns true when [instant] represents Night Mode (before sunrise or at/after sunset).
     */
    fun isNightAt(instant: Instant): Boolean {
        return when (status) {
            SolarCycleStatus.POLAR_DAY -> false
            SolarCycleStatus.POLAR_NIGHT -> true
            SolarCycleStatus.NORMAL, SolarCycleStatus.FALLBACK_SCHEDULE -> {
                val sunrise = sunriseInstant
                val sunset = sunsetInstant
                when {
                    sunrise != null && sunset != null -> {
                        if (!sunrise.isAfter(sunset)) {
                            instant.isBefore(sunrise) || !instant.isBefore(sunset)
                        } else {
                            // Rare edge case where local sunset precedes sunrise (e.g. near polar boundary)
                            !instant.isBefore(sunset) && instant.isBefore(sunrise)
                        }
                    }
                    sunrise != null -> instant.isBefore(sunrise)
                    sunset != null -> !instant.isBefore(sunset)
                    else -> false
                }
            }
        }
    }

    /**
     * Returns the next sunrise or sunset boundary strictly after [instant], if one occurs today.
     */
    fun nextTransitionAfter(instant: Instant): Instant? {
        val candidates = listOfNotNull(sunriseInstant, sunsetInstant)
            .filter { it.isAfter(instant) }
            .sorted()
        return candidates.firstOrNull()
    }
}

/**
 * Pure astronomical sunrise/sunset calculator based on the NOAA / Jean Meeus solar position
 * equations using standard zenith angle 90.833° (accounts for atmospheric refraction and solar
 * disc radius). Uses no sensors and no external dependencies.
 *
 * Compatible with Android minSdk 26+ (`java.time`).
 */
object SolarCalculator {

    private const val OFFICIAL_ZENITH_DEG = 90.833
    private val FALLBACK_SUNRISE_TIME: LocalTime = LocalTime.of(6, 0)
    private val FALLBACK_SUNSET_TIME: LocalTime = LocalTime.of(18, 0)

    /**
     * Computes the sunrise and sunset instants for [localDate] in [zoneId] at ([latitude], [longitude]).
     */
    fun calculate(
        localDate: LocalDate,
        zoneId: ZoneId,
        latitude: Double,
        longitude: Double
    ): SolarDaySchedule {
        val clampedLat = latitude.coerceIn(-89.99, 89.99)
        val clampedLon = normalizeLongitude(longitude)

        // Check surrounding UTC days so longitudes far from UTC (e.g. Alaska, Pacific, East Asia)
        // always map to the exact sunrise/sunset belonging to [localDate] in [zoneId].
        val dayOffsets = listOf(-1L, 0L, 1L)
        val todayEvents = dayOffsets.map { offset ->
            computeUtcEventsForDay(localDate.plusDays(offset), clampedLat, clampedLon)
        }

        val sunriseOnLocalDate = todayEvents
            .mapNotNull { it.sunriseUtc }
            .firstOrNull { it.atZone(zoneId).toLocalDate() == localDate }
        val sunsetOnLocalDate = todayEvents
            .mapNotNull { it.sunsetUtc }
            .firstOrNull { it.atZone(zoneId).toLocalDate() == localDate }

        val centerEvent = todayEvents[1]
        val status = when {
            sunriseOnLocalDate != null || sunsetOnLocalDate != null -> SolarCycleStatus.NORMAL
            centerEvent.polarStatus == SolarCycleStatus.POLAR_DAY -> SolarCycleStatus.POLAR_DAY
            centerEvent.polarStatus == SolarCycleStatus.POLAR_NIGHT -> SolarCycleStatus.POLAR_NIGHT
            else -> {
                // High-latitude transition day where UTC neighbor didn't land on localDate:
                // check solar elevation at local solar noon.
                if (isSunAboveHorizonAtLocalNoon(localDate, zoneId, clampedLat, clampedLon)) {
                    SolarCycleStatus.POLAR_DAY
                } else {
                    SolarCycleStatus.POLAR_NIGHT
                }
            }
        }

        return SolarDaySchedule(
            localDate = localDate,
            zoneId = zoneId,
            sunriseInstant = sunriseOnLocalDate,
            sunsetInstant = sunsetOnLocalDate,
            status = status
        )
    }

    /**
     * Timezone-based fallback schedule (06:00 sunrise / 18:00 sunset local time) used strictly
     * when location permission or coordinates are unavailable.
     */
    fun fallbackSchedule(localDate: LocalDate, zoneId: ZoneId): SolarDaySchedule {
        val sunrise = localDate.atTime(FALLBACK_SUNRISE_TIME).atZone(zoneId).toInstant()
        val sunset = localDate.atTime(FALLBACK_SUNSET_TIME).atZone(zoneId).toInstant()
        return SolarDaySchedule(
            localDate = localDate,
            zoneId = zoneId,
            sunriseInstant = sunrise,
            sunsetInstant = sunset,
            status = SolarCycleStatus.FALLBACK_SCHEDULE
        )
    }

    private data class UtcSolarDayResult(
        val sunriseUtc: Instant?,
        val sunsetUtc: Instant?,
        val polarStatus: SolarCycleStatus
    )

    private data class SolarAngles(
        val eqTimeMinutes: Double,
        val declinationDeg: Double
    )

    private fun computeUtcEventsForDay(
        utcDate: LocalDate,
        latitudeDeg: Double,
        longitudeDeg: Double
    ): UtcSolarDayResult {
        val jdUtcMidnight = utcDate.toEpochDay() + 2440587.5
        val utcMidnightInstant = utcDate.atStartOfDay(ZoneId.of("UTC")).toInstant()

        // First pass at 12:00 UTC
        val noonAngles = computeSolarAngles(jdUtcMidnight + 0.5)
        val initialCosHA = cosHourAngle(latitudeDeg, noonAngles.declinationDeg)

        if (initialCosHA < -1.0) {
            return UtcSolarDayResult(null, null, SolarCycleStatus.POLAR_DAY)
        }
        if (initialCosHA > 1.0) {
            return UtcSolarDayResult(null, null, SolarCycleStatus.POLAR_NIGHT)
        }

        val initialHA = toDegrees(acos(initialCosHA))
        val approxSunriseMin = 720.0 - 4.0 * (longitudeDeg + initialHA) - noonAngles.eqTimeMinutes
        val approxSunsetMin = 720.0 - 4.0 * (longitudeDeg - initialHA) - noonAngles.eqTimeMinutes

        // Second pass at approximate sunrise/sunset UTC instants for ~1-minute accuracy
        val sunriseUtc = refineEventUtcMinutes(jdUtcMidnight, approxSunriseMin, latitudeDeg, longitudeDeg, isSunrise = true)
            ?.let { minutes -> utcMidnightInstant.plusSeconds((minutes * 60.0).roundToLong()) }
        val sunsetUtc = refineEventUtcMinutes(jdUtcMidnight, approxSunsetMin, latitudeDeg, longitudeDeg, isSunrise = false)
            ?.let { minutes -> utcMidnightInstant.plusSeconds((minutes * 60.0).roundToLong()) }

        val polarStatus = when {
            sunriseUtc != null || sunsetUtc != null -> SolarCycleStatus.NORMAL
            isDeclinationSameHemisphere(latitudeDeg, noonAngles.declinationDeg) -> SolarCycleStatus.POLAR_DAY
            else -> SolarCycleStatus.POLAR_NIGHT
        }

        return UtcSolarDayResult(sunriseUtc, sunsetUtc, polarStatus)
    }

    private fun refineEventUtcMinutes(
        jdUtcMidnight: Double,
        approxMinutes: Double,
        latitudeDeg: Double,
        longitudeDeg: Double,
        isSunrise: Boolean
    ): Double? {
        val refinedAngles = computeSolarAngles(jdUtcMidnight + approxMinutes / 1440.0)
        val cosHA = cosHourAngle(latitudeDeg, refinedAngles.declinationDeg)
        if (cosHA < -1.0 || cosHA > 1.0 || cosHA.isNaN()) return null
        val haDeg = toDegrees(acos(cosHA))
        return if (isSunrise) {
            720.0 - 4.0 * (longitudeDeg + haDeg) - refinedAngles.eqTimeMinutes
        } else {
            720.0 - 4.0 * (longitudeDeg - haDeg) - refinedAngles.eqTimeMinutes
        }
    }

    private fun computeSolarAngles(julianDay: Double): SolarAngles {
        val t = (julianDay - 2451545.0) / 36525.0

        val meanLongDeg = normalize360(280.46646 + t * (36000.76983 + t * 0.0003032))
        val meanAnomalyDeg = 357.52911 + t * (35999.05029 - 0.0001537 * t)
        val meanAnomalyRad = toRadians(meanAnomalyDeg)
        val eccentricity = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)

        val eqOfCenter =
            sin(meanAnomalyRad) * (1.914602 - t * (0.004817 + 0.000014 * t)) +
                sin(2.0 * meanAnomalyRad) * (0.019993 - 0.000101 * t) +
                sin(3.0 * meanAnomalyRad) * 0.000289

        val trueLongDeg = meanLongDeg + eqOfCenter
        val omega = 125.04 - 1934.136 * t
        val apparentLongDeg = trueLongDeg - 0.00569 - 0.00478 * sin(toRadians(omega))

        val meanObliqDeg = 23.0 + (26.0 + (21.448 - t * (46.8150 + t * (0.00059 - t * 0.001813))) / 60.0) / 60.0
        val correctedObliqDeg = meanObliqDeg + 0.00256 * cos(toRadians(omega))

        val meanLongRad = toRadians(meanLongDeg)
        val obliqRad = toRadians(correctedObliqDeg)
        val apparentLongRad = toRadians(apparentLongDeg)

        val declinationRad = asin(sin(obliqRad) * sin(apparentLongRad))
        val halfObliqTan = tan(obliqRad / 2.0)
        val y = halfObliqTan * halfObliqTan

        val eqTimeMinutes = 4.0 * toDegrees(
            y * sin(2.0 * meanLongRad) -
                2.0 * eccentricity * sin(meanAnomalyRad) +
                4.0 * eccentricity * y * sin(meanAnomalyRad) * cos(2.0 * meanLongRad) -
                0.5 * y * y * sin(4.0 * meanLongRad) -
                1.25 * eccentricity * eccentricity * sin(2.0 * meanAnomalyRad)
        )

        return SolarAngles(
            eqTimeMinutes = eqTimeMinutes,
            declinationDeg = toDegrees(declinationRad)
        )
    }

    private fun cosHourAngle(latitudeDeg: Double, declinationDeg: Double): Double {
        val latRad = toRadians(latitudeDeg)
        val declRad = toRadians(declinationDeg)
        val zenithRad = toRadians(OFFICIAL_ZENITH_DEG)
        return (cos(zenithRad) / (cos(latRad) * cos(declRad))) - (tan(latRad) * tan(declRad))
    }

    private fun isSunAboveHorizonAtLocalNoon(
        localDate: LocalDate,
        zoneId: ZoneId,
        latitudeDeg: Double,
        longitudeDeg: Double
    ): Boolean {
        val noonInstant = localDate.atTime(12, 0).atZone(zoneId).toInstant()
        val jd = noonInstant.epochSecond / 86400.0 + 2440587.5
        val angles = computeSolarAngles(jd)
        return isDeclinationSameHemisphere(latitudeDeg, angles.declinationDeg) ||
            cosHourAngle(latitudeDeg, angles.declinationDeg) < 0.0
    }

    private fun isDeclinationSameHemisphere(latitudeDeg: Double, declinationDeg: Double): Boolean {
        return (latitudeDeg >= 0.0 && declinationDeg >= 0.0) ||
            (latitudeDeg < 0.0 && declinationDeg < 0.0)
    }

    private fun normalize360(deg: Double): Double {
        val mod = deg % 360.0
        return if (mod < 0.0) mod + 360.0 else mod
    }

    private fun normalizeLongitude(lon: Double): Double {
        var normalized = ((lon + 180.0) % 360.0)
        if (normalized < 0.0) normalized += 360.0
        return normalized - 180.0
    }

    private fun toRadians(deg: Double): Double = deg * (PI / 180.0)

    private fun toDegrees(rad: Double): Double = rad * (180.0 / PI)
}
