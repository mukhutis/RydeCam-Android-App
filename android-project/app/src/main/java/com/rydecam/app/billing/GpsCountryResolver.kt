package com.rydecam.app.billing

import android.content.Context
import android.location.Geocoder
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

/**
 * Secondary location-based country detector backed by Android [Geocoder].
 *
 * Strictly advisory: callers must never allow the GPS-derived country code to override the
 * authoritative Google Play billing country.
 *
 * Compatible with Android minSdk 24 through targetSdk 36.
 */
class GpsCountryResolver(
    private val context: Context,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {
    private val tag = "RydeCamGpsCountry"

    @Volatile
    private var lastLat: Double? = null

    @Volatile
    private var lastLon: Double? = null

    @Volatile
    private var isLookupInFlight: Boolean = false

    @Volatile
    private var lastResolvedCountry: String? = null

    fun resolveCountryIfMoved(
        latitude: Double?,
        longitude: Double?,
        onResolved: (String) -> Unit
    ) {
        if (latitude == null || longitude == null) return
        if (isLookupInFlight) return

        val prevLat = lastLat
        val prevLon = lastLon
        val movedEnough = prevLat == null || prevLon == null ||
            abs(latitude - prevLat) > MIN_DEGREE_DELTA ||
            abs(longitude - prevLon) > MIN_DEGREE_DELTA

        if (!movedEnough && lastResolvedCountry != null) return

        if (!Geocoder.isPresent()) {
            Log.d(tag, "Geocoder unavailable on this device.")
            return
        }

        lastLat = latitude
        lastLon = longitude
        isLookupInFlight = true

        val geocoder = try {
            Geocoder(context, Locale.US)
        } catch (e: Exception) {
            isLookupInFlight = false
            Log.w(tag, "Could not instantiate Geocoder", e)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                geocoder.getFromLocation(
                    latitude,
                    longitude,
                    1,
                    Geocoder.GeocodeListener { addresses ->
                        isLookupInFlight = false
                        val code = addresses.firstOrNull()?.countryCode
                            ?.trim()
                            ?.uppercase(Locale.US)
                            ?.takeIf { it.length == 2 }
                        if (code != null) {
                            lastResolvedCountry = code
                            onResolved(code)
                        }
                    }
                )
            } catch (e: Exception) {
                isLookupInFlight = false
                Log.w(tag, "Async Geocoder lookup failed", e)
            }
        } else {
            scope.launch {
                try {
                    @Suppress("DEPRECATION")
                    val addresses = geocoder.getFromLocation(latitude, longitude, 1)
                    val code = addresses?.firstOrNull()?.countryCode
                        ?.trim()
                        ?.uppercase(Locale.US)
                        ?.takeIf { it.length == 2 }
                    if (code != null) {
                        lastResolvedCountry = code
                        onResolved(code)
                    }
                } catch (e: Exception) {
                    Log.w(tag, "Legacy Geocoder lookup failed", e)
                } finally {
                    isLookupInFlight = false
                }
            }
        }
    }

    companion object {
        // Re-query only after moving roughly ~11 km to conserve CPU, battery, and quota
        private const val MIN_DEGREE_DELTA = 0.1
    }
}
