package com.rydecam.app.theme

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.text.format.DateFormat
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.rydecam.app.settings.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * Resolution basis displayed to the user under Day / Night Mode settings.
 */
enum class DayNightBasis {
    SOLAR_LOCATION,
    FALLBACK_NO_PERMISSION,
    FALLBACK_NO_LOCATION,
    MANUAL_DAY,
    MANUAL_NIGHT
}

data class DayNightState(
    val preference: String = DayNightModeController.MODE_AUTO,
    val isNightMode: Boolean = false,
    val basis: DayNightBasis = DayNightBasis.FALLBACK_NO_PERMISSION,
    val hasLocationPermission: Boolean = false,
    val hasLocationCoordinates: Boolean = false,
    val localDate: LocalDate = LocalDate.now(),
    val zoneId: String = ZoneId.systemDefault().id,
    val sunriseInstant: Instant? = null,
    val sunsetInstant: Instant? = null,
    val sunriseFormatted: String? = null,
    val sunsetFormatted: String? = null,
    val solarStatus: SolarCycleStatus = SolarCycleStatus.FALLBACK_SCHEDULE,
    val nextTransitionInstant: Instant? = null
) {
    val isAutoMode: Boolean
        get() = preference == DayNightModeController.MODE_AUTO

    val isUsingFallbackSchedule: Boolean
        get() = basis == DayNightBasis.FALLBACK_NO_PERMISSION || basis == DayNightBasis.FALLBACK_NO_LOCATION
}

/**
 * Central sunrise/sunset-driven Day/Night mode controller.
 *
 * Strictly uses astronomical sunrise/sunset based on geographic location, local date, and timezone.
 * - Never uses `Sensor.TYPE_LIGHT`, ambient light detection, or lux thresholds.
 * - Never starts background GPS polling; it passively consumes coordinates from the existing
 *   [com.rydecam.app.location.GpsSpeedProvider] telemetry stream and performs a single cached
 *   `lastLocation` lookup when no coordinates exist yet.
 * - Recalculates automatically on date change, timezone change, system time change, meaningful
 *   location movement (~5.5 km), preference change, and scheduled sunrise/sunset boundaries.
 */
class DayNightModeController(
    private val context: Context,
    private val preferencesRepository: UserPreferencesRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
) {
    private val tag = "RydeCamDayNight"

    private val _state = MutableStateFlow(DayNightState())
    val state: StateFlow<DayNightState> = _state.asStateFlow()

    private var currentPreference: String = MODE_AUTO
    private var currentLat: Double? = null
    private var currentLon: Double? = null
    private var lastPersistedNightFlag: Boolean? = null
    private var transitionJob: Job? = null
    private var systemEventsRegistered = false

    private val systemChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_TIMEZONE_CHANGED,
                Intent.ACTION_DATE_CHANGED,
                Intent.ACTION_TIME_CHANGED -> {
                    Log.d(tag, "System time/date/timezone changed (${intent.action}); recalculating sunrise/sunset.")
                    recalculateAndSchedule()
                }
            }
        }
    }

    fun start() {
        registerSystemChangeReceiver()

        // Observe persisted preference & cached coordinates
        scope.launch {
            preferencesRepository.userPreferencesFlow.collectLatest { prefs ->
                var changed = false
                if (currentPreference != prefs.nightModePreference) {
                    currentPreference = normalizePreference(prefs.nightModePreference)
                    changed = true
                }
                if (currentLat == null && currentLon == null &&
                    prefs.solarLastLatitude != null && prefs.solarLastLongitude != null
                ) {
                    currentLat = prefs.solarLastLatitude
                    currentLon = prefs.solarLastLongitude
                    changed = true
                }
                lastPersistedNightFlag = prefs.nightModeEnabled
                if (changed || _state.value.sunriseInstant == null) {
                    recalculateAndSchedule()
                }
            }
        }

        // Check permission & perform a one-shot passive cached location lookup (no polling)
        refreshPermissionAndCachedLocation()
        recalculateAndSchedule()
    }

    fun refreshPermissionAndCachedLocation() {
        val granted = hasLocationPermission()
        if (granted && (currentLat == null || currentLon == null)) {
            readLastKnownLocationOnce()
        }
        recalculateAndSchedule(forceHasPermission = granted)
    }

    /**
     * Passively accepts coordinates emitted by the existing dashcam GPS provider.
     * Recalculates sunrise/sunset only on first fix or when moving >= ~0.05° (~5.5 km).
     */
    fun updateLocation(latitude: Double?, longitude: Double?) {
        if (latitude == null || longitude == null || !latitude.isFinite() || !longitude.isFinite()) {
            return
        }
        val prevLat = currentLat
        val prevLon = currentLon
        val movedMeaningfully = prevLat == null || prevLon == null ||
            abs(latitude - prevLat) >= MIN_LOCATION_DELTA_DEG ||
            abs(longitude - prevLon) >= MIN_LOCATION_DELTA_DEG

        if (!movedMeaningfully) return

        currentLat = latitude
        currentLon = longitude

        scope.launch(Dispatchers.IO) {
            try {
                preferencesRepository.updateSolarLastLocation(latitude, longitude)
            } catch (e: Exception) {
                Log.w(tag, "Unable to cache solar coordinates", e)
            }
        }

        recalculateAndSchedule()
    }

    /**
     * Persists the user's selected mode (`AUTO`, `ALWAYS_OFF`, or `ALWAYS_ON`) and immediately
     * updates the active theme state without touching recording or camera pipelines.
     */
    suspend fun setMode(preference: String) {
        val normalized = normalizePreference(preference)
        currentPreference = normalized
        val computedNight = recalculateAndSchedule()
        preferencesRepository.updateNightMode(normalized, computedNight)
        lastPersistedNightFlag = computedNight
    }

    private fun recalculateAndSchedule(forceHasPermission: Boolean? = null): Boolean {
        val zoneId = ZoneId.systemDefault()
        val now = Instant.now()
        val localDate = now.atZone(zoneId).toLocalDate()
        val hasPerm = forceHasPermission ?: hasLocationPermission()
        val lat = currentLat
        val lon = currentLon
        val hasCoords = lat != null && lon != null

        val schedule = if (lat != null && lon != null) {
            SolarCalculator.calculate(
                localDate = localDate,
                zoneId = zoneId,
                latitude = lat,
                longitude = lon
            )
        } else {
            SolarCalculator.fallbackSchedule(localDate = localDate, zoneId = zoneId)
        }

        val isNight = when (currentPreference) {
            MODE_ALWAYS_NIGHT -> true
            MODE_ALWAYS_DAY -> false
            else -> schedule.isNightAt(now)
        }

        val basis = when (currentPreference) {
            MODE_ALWAYS_NIGHT -> DayNightBasis.MANUAL_NIGHT
            MODE_ALWAYS_DAY -> DayNightBasis.MANUAL_DAY
            else -> when {
                hasCoords -> DayNightBasis.SOLAR_LOCATION
                !hasPerm -> DayNightBasis.FALLBACK_NO_PERMISSION
                else -> DayNightBasis.FALLBACK_NO_LOCATION
            }
        }

        val nextTransition = if (currentPreference == MODE_AUTO) {
            computeNextWakeInstant(now, localDate, zoneId, lat, lon, schedule)
        } else {
            null
        }

        val use24Hour = try {
            DateFormat.is24HourFormat(context)
        } catch (_: Exception) {
            true
        }
        val timeFormatter = DateTimeFormatter.ofPattern(
            if (use24Hour) "HH:mm" else "h:mm a",
            Locale.getDefault()
        )

        _state.value = DayNightState(
            preference = currentPreference,
            isNightMode = isNight,
            basis = basis,
            hasLocationPermission = hasPerm,
            hasLocationCoordinates = hasCoords,
            localDate = localDate,
            zoneId = zoneId.id,
            sunriseInstant = schedule.sunriseInstant,
            sunsetInstant = schedule.sunsetInstant,
            sunriseFormatted = schedule.sunriseInstant?.atZone(zoneId)?.format(timeFormatter),
            sunsetFormatted = schedule.sunsetInstant?.atZone(zoneId)?.format(timeFormatter),
            solarStatus = schedule.status,
            nextTransitionInstant = nextTransition
        )

        // Keep DataStore's derived flag in sync only when it actually flips
        if (lastPersistedNightFlag != isNight) {
            lastPersistedNightFlag = isNight
            scope.launch(Dispatchers.IO) {
                try {
                    preferencesRepository.updateNightMode(currentPreference, isNight)
                } catch (_: Exception) {
                }
            }
        }

        scheduleNextTransition(now, nextTransition, localDate, zoneId)
        return isNight
    }

    private fun computeNextWakeInstant(
        now: Instant,
        localDate: LocalDate,
        zoneId: ZoneId,
        lat: Double?,
        lon: Double?,
        todaySchedule: SolarDaySchedule
    ): Instant? {
        todaySchedule.nextTransitionAfter(now)?.let { return it }
        // No more transitions today; look at tomorrow's sunrise/sunset
        val tomorrow = localDate.plusDays(1)
        val tomorrowSchedule = if (lat != null && lon != null) {
            SolarCalculator.calculate(tomorrow, zoneId, lat, lon)
        } else {
            SolarCalculator.fallbackSchedule(tomorrow, zoneId)
        }
        return tomorrowSchedule.nextTransitionAfter(now)
            ?: tomorrow.atStartOfDay(zoneId).toInstant()
    }

    private fun scheduleNextTransition(
        now: Instant,
        nextTransition: Instant?,
        localDate: LocalDate,
        zoneId: ZoneId
    ) {
        transitionJob?.cancel()
        if (currentPreference != MODE_AUTO) return

        val startOfTomorrow = localDate.plusDays(1).atStartOfDay(zoneId).toInstant()
        val target = listOfNotNull(nextTransition, startOfTomorrow)
            .filter { it.isAfter(now) }
            .minOrNull() ?: startOfTomorrow

        val delayMillis = ((target.toEpochMilli() - now.toEpochMilli()) + 1_000L)
            .coerceIn(5_000L, MAX_SCHEDULE_DELAY_MS)

        transitionJob = scope.launch {
            delay(delayMillis)
            if (isActive) {
                Log.d(tag, "Scheduled sunrise/sunset or midnight boundary reached; recalculating.")
                recalculateAndSchedule()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun readLastKnownLocationOnce() {
        if (!hasLocationPermission()) return
        try {
            val fused = LocationServices.getFusedLocationProviderClient(context)
            fused.lastLocation
                .addOnSuccessListener { location ->
                    if (location != null) {
                        updateLocation(location.latitude, location.longitude)
                    } else {
                        readPlatformLastKnownFallback()
                    }
                }
                .addOnFailureListener {
                    readPlatformLastKnownFallback()
                }
        } catch (e: SecurityException) {
            Log.w(tag, "Location permission revoked before cached fix lookup", e)
        } catch (e: Exception) {
            Log.w(tag, "Fused lastLocation lookup failed", e)
            readPlatformLastKnownFallback()
        }
    }

    @SuppressLint("MissingPermission")
    private fun readPlatformLastKnownFallback() {
        if (!hasLocationPermission()) return
        try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
            val gpsLoc = if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            } else null
            val netLoc = if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            } else null
            val passiveLoc = if (lm.isProviderEnabled(LocationManager.PASSIVE_PROVIDER)) {
                lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
            } else null
            val best = gpsLoc ?: netLoc ?: passiveLoc
            if (best != null) {
                updateLocation(best.latitude, best.longitude)
            }
        } catch (e: Exception) {
            Log.w(tag, "Platform cached location lookup failed", e)
        }
    }

    private fun registerSystemChangeReceiver() {
        if (systemEventsRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
        }
        try {
            ContextCompat.registerReceiver(
                context,
                systemChangeReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            systemEventsRegistered = true
        } catch (e: Exception) {
            Log.w(tag, "Failed to register system time/timezone receiver", e)
        }
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    private fun normalizePreference(raw: String?): String {
        return when (raw) {
            MODE_ALWAYS_NIGHT -> MODE_ALWAYS_NIGHT
            MODE_ALWAYS_DAY -> MODE_ALWAYS_DAY
            else -> MODE_AUTO
        }
    }

    companion object {
        const val MODE_AUTO = "AUTO"
        const val MODE_ALWAYS_DAY = "ALWAYS_OFF"
        const val MODE_ALWAYS_NIGHT = "ALWAYS_ON"

        private const val MIN_LOCATION_DELTA_DEG = 0.05 // ~5.5 km
        private const val MAX_SCHEDULE_DELAY_MS = 6L * 60L * 60L * 1000L // 6h cap to recover cleanly after Doze
    }
}
