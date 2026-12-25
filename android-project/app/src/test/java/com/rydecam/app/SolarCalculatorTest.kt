package com.rydecam.app

import com.rydecam.app.theme.SolarCalculator
import com.rydecam.app.theme.SolarCycleStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

class SolarCalculatorTest {

    @Test
    fun londonSummerSolstice_calculatesAccurateSunriseAndSunset() {
        val zone = ZoneId.of("Europe/London")
        val date = LocalDate.of(2026, 6, 21)
        val schedule = SolarCalculator.calculate(date, zone, latitude = 51.5074, longitude = -0.1278)

        assertEquals(SolarCycleStatus.NORMAL, schedule.status)
        assertNotNull(schedule.sunriseInstant)
        assertNotNull(schedule.sunsetInstant)

        val sunriseLocal = schedule.sunriseInstant!!.atZone(zone).toLocalTime()
        val sunsetLocal = schedule.sunsetInstant!!.atZone(zone).toLocalTime()

        // Expected ~04:43 BST and ~21:21 BST
        assertTrue("Unexpected London summer sunrise: $sunriseLocal", abs(sunriseLocal.toSecondOfDay() - LocalTime.of(4, 43).toSecondOfDay()) < 180)
        assertTrue("Unexpected London summer sunset: $sunsetLocal", abs(sunsetLocal.toSecondOfDay() - LocalTime.of(21, 21).toSecondOfDay()) < 180)

        assertTrue(schedule.isNightAt(date.atTime(4, 0).atZone(zone).toInstant()))
        assertFalse(schedule.isNightAt(date.atTime(12, 0).atZone(zone).toInstant()))
        assertTrue(schedule.isNightAt(date.atTime(22, 0).atZone(zone).toInstant()))
    }

    @Test
    fun tokyoWinterEquinoxRange_handlesUtcPlusNineDayRollover() {
        val zone = ZoneId.of("Asia/Tokyo")
        val date = LocalDate.of(2026, 12, 21)
        val schedule = SolarCalculator.calculate(date, zone, latitude = 35.6762, longitude = 139.6503)

        assertEquals(SolarCycleStatus.NORMAL, schedule.status)
        val sunriseLocal = schedule.sunriseInstant!!.atZone(zone).toLocalTime()
        val sunsetLocal = schedule.sunsetInstant!!.atZone(zone).toLocalTime()

        // Expected ~06:47 JST and ~16:32 JST
        assertTrue("Unexpected Tokyo winter sunrise: $sunriseLocal", abs(sunriseLocal.toSecondOfDay() - LocalTime.of(6, 47).toSecondOfDay()) < 180)
        assertTrue("Unexpected Tokyo winter sunset: $sunsetLocal", abs(sunsetLocal.toSecondOfDay() - LocalTime.of(16, 32).toSecondOfDay()) < 180)
    }

    @Test
    fun sydneyDecember_southernHemisphereSummer() {
        val zone = ZoneId.of("Australia/Sydney")
        val date = LocalDate.of(2026, 12, 21)
        val schedule = SolarCalculator.calculate(date, zone, latitude = -33.8688, longitude = 151.2093)

        assertEquals(SolarCycleStatus.NORMAL, schedule.status)
        val sunriseLocal = schedule.sunriseInstant!!.atZone(zone).toLocalTime()
        val sunsetLocal = schedule.sunsetInstant!!.atZone(zone).toLocalTime()

        // Expected ~05:41 AEDT and ~20:05 AEDT
        assertTrue("Unexpected Sydney summer sunrise: $sunriseLocal", abs(sunriseLocal.toSecondOfDay() - LocalTime.of(5, 41).toSecondOfDay()) < 180)
        assertTrue("Unexpected Sydney summer sunset: $sunsetLocal", abs(sunsetLocal.toSecondOfDay() - LocalTime.of(20, 5).toSecondOfDay()) < 180)
    }

    @Test
    fun polarLatitude_handlesPolarDayAndPolarNight() {
        val zone = ZoneId.of("Europe/Oslo")
        // Tromso, Norway (69.6492 N)
        val summer = SolarCalculator.calculate(LocalDate.of(2026, 6, 21), zone, 69.6492, 18.9553)
        val winter = SolarCalculator.calculate(LocalDate.of(2026, 12, 21), zone, 69.6492, 18.9553)

        assertEquals(SolarCycleStatus.POLAR_DAY, summer.status)
        assertFalse(summer.isNightAt(LocalDate.of(2026, 6, 21).atTime(1, 0).atZone(zone).toInstant()))

        assertEquals(SolarCycleStatus.POLAR_NIGHT, winter.status)
        assertTrue(winter.isNightAt(LocalDate.of(2026, 12, 21).atTime(12, 0).atZone(zone).toInstant()))
    }

    @Test
    fun fallbackSchedule_switchesAtSixAndEighteenLocalTime() {
        val zone = ZoneId.of("America/New_York")
        val date = LocalDate.of(2026, 3, 15)
        val fallback = SolarCalculator.fallbackSchedule(date, zone)

        assertEquals(SolarCycleStatus.FALLBACK_SCHEDULE, fallback.status)
        assertTrue(fallback.isNightAt(date.atTime(5, 59).atZone(zone).toInstant()))
        assertFalse(fallback.isNightAt(date.atTime(6, 0).atZone(zone).toInstant()))
        assertFalse(fallback.isNightAt(date.atTime(17, 59).atZone(zone).toInstant()))
        assertTrue(fallback.isNightAt(date.atTime(18, 0).atZone(zone).toInstant()))
    }
}
