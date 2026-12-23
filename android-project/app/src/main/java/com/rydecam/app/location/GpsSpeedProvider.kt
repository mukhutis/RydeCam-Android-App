package com.rydecam.app.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class GpsSpeedProvider(
    private val context: Context,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Default)
) {
    private val tag = "RydeCamGpsSpeed"
    private val fusedClient: FusedLocationProviderClient = LocationServices.getFusedLocationProviderClient(context)

    private val _telemetry = MutableStateFlow(GpsTelemetry())
    val telemetry: StateFlow<GpsTelemetry> = _telemetry.asStateFlow()

    @Volatile
    private var isTracking = false
    private val maxAcceptableAccuracyMeters = 120.0f
    private val stalenessThresholdMillis = 8000L

    private var lastAcceptedLocation: Location? = null
    private var cumulativeDistanceMeters: Double = 0.0

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let { location ->
                processLocationUpdate(location)
            }
        }
    }

    init {
        scope.launch {
            while (isActive) {
                delay(1000)
                val current = _telemetry.value
                val now = System.currentTimeMillis()
                if (current.isGpsLocked && (now - current.lastUpdateTimestampMillis) > stalenessThresholdMillis) {
                    _telemetry.value = current.copy(isSignalStale = true)
                }
            }
        }
    }

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    fun startTracking() {
        if (isTracking) return
        if (!hasLocationPermission()) {
            Log.w(tag, "Cannot start GPS tracking yet: location permission not granted.")
            return
        }

        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val priority = if (fineGranted) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        val request = LocationRequest.Builder(priority, 1000L)
            .setMinUpdateIntervalMillis(500L)
            .setMinUpdateDistanceMeters(0f)
            .build()

        try {
            fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
            isTracking = true
            Log.d(tag, "GPS updates requested (fine=$fineGranted).")

            // Immediately request cached & fresh single fix so HUD locks rapidly
            fusedClient.lastLocation.addOnSuccessListener { cached ->
                if (cached != null) {
                    processLocationUpdate(cached, markFresh = true)
                }
            }

            val currentReq = CurrentLocationRequest.Builder()
                .setPriority(priority)
                .setDurationMillis(15_000L)
                .setMaxUpdateAgeMillis(5_000L)
                .build()

            fusedClient.getCurrentLocation(currentReq, null).addOnSuccessListener { fresh ->
                if (fresh != null) {
                    processLocationUpdate(fresh, markFresh = true)
                } else {
                    tryPlatformLastKnownFallback()
                }
            }.addOnFailureListener {
                tryPlatformLastKnownFallback()
            }
        } catch (e: SecurityException) {
            isTracking = false
            Log.e(tag, "Location permission missing", e)
        } catch (e: Exception) {
            isTracking = false
            Log.e(tag, "Failed to request FusedLocation updates", e)
            tryPlatformLastKnownFallback()
        }
    }

    @SuppressLint("MissingPermission")
    private fun tryPlatformLastKnownFallback() {
        if (!hasLocationPermission()) return
        try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
            val gpsLoc = if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            } else null
            val netLoc = if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            } else null
            val best = gpsLoc ?: netLoc
            if (best != null) {
                processLocationUpdate(best, markFresh = true)
            }
        } catch (e: Exception) {
            Log.w(tag, "Platform lastKnownLocation fallback unavailable", e)
        }
    }

    fun stopTracking() {
        if (!isTracking) return
        isTracking = false
        try {
            fusedClient.removeLocationUpdates(locationCallback)
        } catch (_: Exception) {
        }
        _telemetry.value = GpsTelemetry()
        Log.d(tag, "GPS updates stopped.")
    }

    private fun processLocationUpdate(location: Location, markFresh: Boolean = true) {
        val now = System.currentTimeMillis()
        val accuracy = if (location.hasAccuracy()) location.accuracy else 25.0f

        if (accuracy > maxAcceptableAccuracyMeters) {
            Log.w(tag, "GPS reading discarded due to poor accuracy: $accuracy meters")
            return
        }

        val prev = lastAcceptedLocation
        var computedFallbackSpeedMps = 0.0
        if (prev != null) {
            val deltaMeters = prev.distanceTo(location).toDouble()
            // Ignore static GPS jitter (< 2m) or impossible teleports (> 150m/s)
            if (deltaMeters in 2.0..150.0) {
                cumulativeDistanceMeters += deltaMeters
                val deltaNanos = (location.elapsedRealtimeNanos - prev.elapsedRealtimeNanos).coerceAtLeast(0L)
                val deltaSec = if (deltaNanos > 0L) deltaNanos / 1_000_000_000.0 else (location.time - prev.time) / 1000.0
                if (deltaSec in 0.25..10.0) {
                    computedFallbackSpeedMps = (deltaMeters / deltaSec).coerceAtLeast(0.0)
                }
            }
        }
        lastAcceptedLocation = location

        val speedMps = if (location.hasSpeed()) {
            location.speed.toDouble().coerceAtLeast(0.0)
        } else {
            computedFallbackSpeedMps
        }
        val rawSpeedKmh = speedMps * 3.6
        // Clamp stationary GPS drift (< 0.8 km/h) cleanly to 0 km/h
        val speedKmh = if (rawSpeedKmh < 0.8) 0.0 else rawSpeedKmh
        val speedMph = speedKmh * 0.621371
        val tripKm = cumulativeDistanceMeters / 1000.0
        val tripMiles = tripKm * 0.621371
        val sampleElapsedNanos = if (markFresh) {
            SystemClock.elapsedRealtimeNanos()
        } else if (location.elapsedRealtimeNanos > 0L) {
            location.elapsedRealtimeNanos
        } else {
            SystemClock.elapsedRealtimeNanos()
        }

        _telemetry.value = GpsTelemetry(
            speedKmh = speedKmh,
            speedMph = speedMph,
            tripDistanceKm = tripKm,
            tripDistanceMiles = tripMiles,
            latitude = location.latitude,
            longitude = location.longitude,
            altitudeMeters = if (location.hasAltitude()) location.altitude else null,
            bearingDegrees = if (location.hasBearing()) location.bearing else null,
            accuracyMeters = accuracy,
            isGpsLocked = true,
            lastUpdateTimestampMillis = if (markFresh) now else location.time,
            elapsedRealtimeNanos = sampleElapsedNanos,
            isSignalStale = false
        )
    }
}
