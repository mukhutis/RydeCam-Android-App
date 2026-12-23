package com.rydecam.app.recording

import android.os.SystemClock
import com.rydecam.app.location.GpsTelemetry
import kotlin.math.abs

/**
 * A single GPS telemetry reading pinned to both monotonic [elapsedRealtimeNanos]
 * (matching video presentation timestamp offsets) and wall-clock [wallTimeMillis].
 */
data class GpsFrameSample(
    val elapsedRealtimeNanos: Long,
    val wallTimeMillis: Long,
    val speedKmh: Double,
    val latitude: Double?,
    val longitude: Double?,
    val isGpsAvailable: Boolean
)

/**
 * Maintains a thread-safe rolling timeline of GPS samples so each finalized
 * video frame can be stamped with the exact speed, coordinates, and timestamp
 * corresponding to that frame's presentation timestamp.
 */
class GpsTrackRecorder(
    private val maxSamples: Int = 2400 // ~20 minutes at 2 Hz
) {
    private val lock = Any()
    private val samples = ArrayDeque<GpsFrameSample>()

    fun recordSample(telemetry: GpsTelemetry) {
        val nowElapsed = SystemClock.elapsedRealtimeNanos()
        val nowWall = System.currentTimeMillis()
        val isAvailable = telemetry.isGpsLocked &&
            !telemetry.isSignalStale &&
            telemetry.latitude != null &&
            telemetry.longitude != null

        val clampedSpeedKmh = if (isAvailable) {
            if (telemetry.speedKmh < 0.8) 0.0 else telemetry.speedKmh
        } else {
            0.0
        }

        val sampleElapsed = if (isAvailable && telemetry.elapsedRealtimeNanos > 0L && abs(nowElapsed - telemetry.elapsedRealtimeNanos) < 15_000_000_000L) {
            telemetry.elapsedRealtimeNanos
        } else {
            nowElapsed
        }

        val sample = GpsFrameSample(
            elapsedRealtimeNanos = sampleElapsed,
            wallTimeMillis = nowWall,
            speedKmh = clampedSpeedKmh,
            latitude = if (isAvailable) telemetry.latitude else null,
            longitude = if (isAvailable) telemetry.longitude else null,
            isGpsAvailable = isAvailable
        )
        appendLocked(sample)
    }

    fun markSegmentStart(
        startElapsedNanos: Long,
        startWallMillis: Long,
        initialTelemetry: GpsTelemetry
    ) {
        val isAvailable = initialTelemetry.isGpsLocked &&
            !initialTelemetry.isSignalStale &&
            initialTelemetry.latitude != null &&
            initialTelemetry.longitude != null
        val clampedSpeedKmh = if (isAvailable) {
            if (initialTelemetry.speedKmh < 0.8) 0.0 else initialTelemetry.speedKmh
        } else {
            0.0
        }
        appendLocked(
            GpsFrameSample(
                elapsedRealtimeNanos = startElapsedNanos,
                wallTimeMillis = startWallMillis,
                speedKmh = clampedSpeedKmh,
                latitude = if (isAvailable) initialTelemetry.latitude else null,
                longitude = if (isAvailable) initialTelemetry.longitude else null,
                isGpsAvailable = isAvailable
            )
        )
    }

    private fun appendLocked(sample: GpsFrameSample) {
        synchronized(lock) {
            // Keep samples ordered monotonically by elapsedRealtimeNanos.
            if (samples.isNotEmpty() && sample.elapsedRealtimeNanos < samples.last().elapsedRealtimeNanos) {
                val adjusted = sample.copy(elapsedRealtimeNanos = samples.last().elapsedRealtimeNanos + 1L)
                samples.addLast(adjusted)
            } else {
                samples.addLast(sample)
            }
            while (samples.size > maxSamples) {
                samples.removeFirst()
            }
        }
    }

    fun snapshotForWindow(
        startElapsedNanos: Long,
        endElapsedNanos: Long
    ): List<GpsFrameSample> {
        val windowStart = startElapsedNanos - PRE_WINDOW_PADDING_NANOS
        val windowEnd = endElapsedNanos + POST_WINDOW_PADDING_NANOS
        synchronized(lock) {
            return samples
                .filter { it.elapsedRealtimeNanos in windowStart..windowEnd }
                .sortedBy { it.elapsedRealtimeNanos }
        }
    }

    companion object {
        private const val PRE_WINDOW_PADDING_NANOS = 5_000_000_000L // 5s
        private const val POST_WINDOW_PADDING_NANOS = 2_000_000_000L // 2s
        private const val MAX_INTERPOLATION_GAP_NANOS = 5_000_000_000L // 5s
        private const val MAX_STALENESS_NANOS = 8_000_000_000L // 8s

        /**
         * Returns the GPS sample synchronized to [targetElapsedNanos].
         * Linearly interpolates speed and coordinates when bracketed by two valid fixes
         * within 5 seconds; otherwise selects the nearest fresh sample or reports GPS unavailable.
         */
        fun sampleAt(
            samples: List<GpsFrameSample>,
            targetElapsedNanos: Long,
            fallbackWallMillis: Long
        ): GpsFrameSample {
            if (samples.isEmpty()) {
                return unavailable(targetElapsedNanos, fallbackWallMillis)
            }

            // Binary search for insertion index
            var low = 0
            var high = samples.size - 1
            while (low <= high) {
                val mid = (low + high) ushr 1
                val midVal = samples[mid].elapsedRealtimeNanos
                when {
                    midVal < targetElapsedNanos -> low = mid + 1
                    midVal > targetElapsedNanos -> high = mid - 1
                    else -> return normalize(samples[mid], targetElapsedNanos, fallbackWallMillis)
                }
            }

            val prev = if (high >= 0) samples[high] else null
            val next = if (low < samples.size) samples[low] else null

            // Interpolate cleanly between two valid bracketing fixes
            if (prev != null && next != null && prev.isGpsAvailable && next.isGpsAvailable) {
                val gap = next.elapsedRealtimeNanos - prev.elapsedRealtimeNanos
                if (gap in 1L..MAX_INTERPOLATION_GAP_NANOS &&
                    prev.latitude != null && prev.longitude != null &&
                    next.latitude != null && next.longitude != null
                ) {
                    val fraction = (targetElapsedNanos - prev.elapsedRealtimeNanos).toDouble() / gap.toDouble()
                    val interpSpeed = prev.speedKmh + (next.speedKmh - prev.speedKmh) * fraction
                    val interpLat = prev.latitude + (next.latitude - prev.latitude) * fraction
                    val interpLon = prev.longitude + (next.longitude - prev.longitude) * fraction
                    return GpsFrameSample(
                        elapsedRealtimeNanos = targetElapsedNanos,
                        wallTimeMillis = fallbackWallMillis,
                        speedKmh = if (interpSpeed < 0.8) 0.0 else interpSpeed,
                        latitude = interpLat,
                        longitude = interpLon,
                        isGpsAvailable = true
                    )
                }
            }

            // Choose nearest sample if within staleness threshold
            val nearest = when {
                prev == null -> next
                next == null -> prev
                abs(targetElapsedNanos - prev.elapsedRealtimeNanos) <= abs(next.elapsedRealtimeNanos - targetElapsedNanos) -> prev
                else -> next
            } ?: return unavailable(targetElapsedNanos, fallbackWallMillis)

            val delta = abs(targetElapsedNanos - nearest.elapsedRealtimeNanos)
            if (delta > MAX_STALENESS_NANOS || !nearest.isGpsAvailable) {
                return unavailable(targetElapsedNanos, fallbackWallMillis)
            }
            return normalize(nearest, targetElapsedNanos, fallbackWallMillis)
        }

        private fun normalize(
            sample: GpsFrameSample,
            targetElapsedNanos: Long,
            fallbackWallMillis: Long
        ): GpsFrameSample {
            val valid = sample.isGpsAvailable && sample.latitude != null && sample.longitude != null
            return GpsFrameSample(
                elapsedRealtimeNanos = targetElapsedNanos,
                wallTimeMillis = fallbackWallMillis,
                speedKmh = if (valid && sample.speedKmh >= 0.8) sample.speedKmh else 0.0,
                latitude = if (valid) sample.latitude else null,
                longitude = if (valid) sample.longitude else null,
                isGpsAvailable = valid
            )
        }

        private fun unavailable(targetElapsedNanos: Long, wallMillis: Long): GpsFrameSample =
            GpsFrameSample(
                elapsedRealtimeNanos = targetElapsedNanos,
                wallTimeMillis = wallMillis,
                speedKmh = 0.0,
                latitude = null,
                longitude = null,
                isGpsAvailable = false
            )
    }
}
