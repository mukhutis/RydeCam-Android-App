package com.rydecam.app.tsr

import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Recognized regulatory speed limit sign metadata produced by on-device Optical TSR or manual input.
 */
data class SpeedLimitSign(
    val limitKmh: Int,
    val limitMph: Int,
    val detectedAtMillis: Long,
    val confidencePercent: Int,
    val rawText: String = "",
    val source: String = SOURCE_OPTICAL_TSR
) {
    fun getDisplayLimit(speedUnit: String): Int {
        return if (isMphUnit(speedUnit)) limitMph else limitKmh
    }

    companion object {
        const val SOURCE_OPTICAL_TSR = "OPTICAL_TSR"
        const val SOURCE_MANUAL = "MANUAL"

        fun fromKmh(
            limitKmh: Int,
            confidencePercent: Int = 95,
            rawText: String = "",
            source: String = SOURCE_OPTICAL_TSR,
            detectedAtMillis: Long = System.currentTimeMillis()
        ): SpeedLimitSign {
            return SpeedLimitSign(
                limitKmh = limitKmh,
                limitMph = (limitKmh * 0.621371).roundToInt(),
                detectedAtMillis = detectedAtMillis,
                confidencePercent = confidencePercent.coerceIn(0, 100),
                rawText = rawText,
                source = source
            )
        }

        fun fromMph(
            limitMph: Int,
            confidencePercent: Int = 95,
            rawText: String = "",
            source: String = SOURCE_OPTICAL_TSR,
            detectedAtMillis: Long = System.currentTimeMillis()
        ): SpeedLimitSign {
            return SpeedLimitSign(
                limitKmh = (limitMph / 0.621371).roundToInt(),
                limitMph = limitMph,
                detectedAtMillis = detectedAtMillis,
                confidencePercent = confidencePercent.coerceIn(0, 100),
                rawText = rawText,
                source = source
            )
        }

        fun isMphUnit(speedUnit: String): Boolean {
            return speedUnit.equals("MPH", ignoreCase = true) ||
                speedUnit.equals("M/HR", ignoreCase = true)
        }
    }
}

/**
 * Pure OCR candidate extracted from an ML Kit text block prior to temporal consensus filtering.
 */
data class ParsedSpeedCandidate(
    val value: Int,
    val unit: String, // "KMH" or "MPH"
    val confidencePercent: Int,
    val hasKeywordContext: Boolean,
    val rawText: String
)

/**
 * Conservative automotive parser that extracts speed-limit values from ML Kit OCR blocks while
 * rejecting street addresses, timestamps, highway route numbers, distances, and random numbers.
 */
object TrafficSignParser {

    private val VALID_KMH_LIMITS = setOf(20, 25, 30, 35, 40, 45, 50, 55, 60, 65, 70, 80, 90, 100, 110, 120, 130)
    private val VALID_MPH_LIMITS = setOf(15, 20, 25, 30, 35, 40, 45, 50, 55, 60, 65, 70, 75, 80)

    private val CONTEXT_KEYWORDS_REGEX = Regex(
        """\b(SPEED\s*LIMIT|MAX\s*SPEED|LIMIT|MAXIMUM|SPEED|SCHOOL\s*ZONE|ZONE|KM/H|KMH|KPH|MPH)\b""",
        RegexOption.IGNORE_CASE
    )
    private val KMH_UNIT_REGEX = Regex("""\b(KM/H|KMH|KPH)\b""", RegexOption.IGNORE_CASE)
    private val MPH_UNIT_REGEX = Regex("""\bMPH\b""", RegexOption.IGNORE_CASE)

    // Matches a standalone 2- or 3-digit integer token without adjacent letters, hyphens, colons, or symbols
    private val STANDALONE_NUMBER_REGEX = Regex("""(?<![A-Za-z0-9:./$-])(\d{2,3})(?![A-Za-z0-9:./%$-])""")
    // Rejects lines that look like highway exits, distances, weights, years, or road numbers
    private val NOISE_LINE_REGEX = Regex(
        """\b(EXIT|MILE|MILES|KM|FT|FEET|METERS|TON|TONS|KG|LBS|AM|PM|AVE|ST|RD|BLVD|HWY|RTE|ROUTE|NO|UNIT|PHONE|TEL|CALL)\b""",
        RegexOption.IGNORE_CASE
    )
    private val EXPLICIT_LIMIT_PAIR_REGEX = Regex(
        """(?:SPEED\s*LIMIT|MAX\s*SPEED|MAXIMUM|LIMIT|SPEED)[^\d]{0,12}(\d{2,3})(?:\s*(KM/H|KMH|KPH|MPH))?""",
        RegexOption.IGNORE_CASE
    )
    private val VALUE_WITH_UNIT_REGEX = Regex(
        """(\d{2,3})\s*(KM/H|KMH|KPH|MPH)\b""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Parses ML Kit recognized [Text] and returns the highest-confidence speed-limit candidate
     * found inside the valid upper/middle roadside region of the frame.
     */
    fun extractBestCandidate(
        visionText: Text,
        frameHeight: Int,
        preferredSpeedUnit: String
    ): ParsedSpeedCandidate? {
        val preferMph = SpeedLimitSign.isMphUnit(preferredSpeedUnit)
        var best: ParsedSpeedCandidate? = null

        for (block in visionText.textBlocks) {
            val box = block.boundingBox
            // Ignore bottom 25% of frame where hood reflections, dashboard displays, or bumper text sit
            if (box != null && frameHeight > 0 && box.top > frameHeight * 0.78f) {
                continue
            }

            val candidate = parseBlockText(block.text, preferMph) ?: continue
            if (best == null || candidate.confidencePercent > best.confidencePercent) {
                best = candidate
            }
        }

        return best
    }

    internal fun parseBlockText(rawBlockText: String, preferMph: Boolean): ParsedSpeedCandidate? {
        val normalized = rawBlockText
            .replace("\n", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (normalized.isEmpty() || normalized.length > 64) return null

        val upper = normalized.uppercase(Locale.US)

        // Pass 1: Explicit keyword + number ("SPEED LIMIT 60", "MAX SPEED 80", "LIMIT 50")
        EXPLICIT_LIMIT_PAIR_REGEX.find(upper)?.let { match ->
            val value = match.groupValues[1].toIntOrNull() ?: return@let
            val unitToken = match.groupValues[2]
            val unit = when {
                unitToken.contains("MPH") -> "MPH"
                unitToken.contains("KM") || unitToken.contains("KP") -> "KMH"
                preferMph -> "MPH"
                else -> "KMH"
            }
            if (isValidLimit(value, unit)) {
                return ParsedSpeedCandidate(
                    value = value,
                    unit = unit,
                    confidencePercent = 96,
                    hasKeywordContext = true,
                    rawText = normalized
                )
            }
        }

        // Pass 2: Explicit number + speed unit ("60 KM/H", "45 MPH")
        VALUE_WITH_UNIT_REGEX.find(upper)?.let { match ->
            val value = match.groupValues[1].toIntOrNull() ?: return@let
            val unitToken = match.groupValues[2]
            val unit = if (unitToken.contains("MPH")) "MPH" else "KMH"
            if (isValidLimit(value, unit)) {
                return ParsedSpeedCandidate(
                    value = value,
                    unit = unit,
                    confidencePercent = 94,
                    hasKeywordContext = true,
                    rawText = normalized
                )
            }
        }

        // Pass 3: Bare regulatory circular/rectangular sign showing only the number (e.g., "60", "80")
        val hasContext = CONTEXT_KEYWORDS_REGEX.containsMatchIn(upper)
        if (!hasContext && NOISE_LINE_REGEX.containsMatchIn(upper)) return null

        val detectedUnit = when {
            MPH_UNIT_REGEX.containsMatchIn(upper) -> "MPH"
            KMH_UNIT_REGEX.containsMatchIn(upper) -> "KMH"
            preferMph -> "MPH"
            else -> "KMH"
        }

        val tokens = STANDALONE_NUMBER_REGEX.findAll(upper).toList()
        // For bare numeric signs with no keyword context, require a very clean short block
        // containing a single number token so addresses/prices/phone numbers are ignored.
        if (!hasContext && (tokens.size != 1 || normalized.length > 6)) return null

        for (token in tokens) {
            val value = token.groupValues[1].toIntOrNull() ?: continue
            // Real-world speed limits are almost always multiples of 5 (reject e.g. 23, 47, 81)
            if (value % 5 != 0) continue
            if (!isValidLimit(value, detectedUnit)) continue

            return ParsedSpeedCandidate(
                value = value,
                unit = detectedUnit,
                confidencePercent = if (hasContext) 90 else 78,
                hasKeywordContext = hasContext,
                rawText = normalized
            )
        }

        return null
    }

    private fun isValidLimit(value: Int, unit: String): Boolean {
        return if (unit == "MPH") {
            value in VALID_MPH_LIMITS
        } else {
            value in VALID_KMH_LIMITS
        }
    }
}

/**
 * Rolling temporal filter requiring repeated confirmation for bare numeric signs before updating
 * the active HUD speed limit. Keyword-backed signs (e.g., "SPEED LIMIT 60") confirm immediately.
 */
class SignConsensusTracker(
    private val windowMs: Long = 3500L,
    private val requiredBareHits: Int = 2
) {
    private data class Sighting(val key: String, val timestampMs: Long)

    private val recentSightings = ArrayDeque<Sighting>()

    fun submit(candidate: ParsedSpeedCandidate, nowMs: Long = SystemClock.elapsedRealtime()): SpeedLimitSign? {
        while (recentSightings.isNotEmpty() && nowMs - recentSightings.first().timestampMs > windowMs) {
            recentSightings.removeFirst()
        }

        val key = "${candidate.unit}:${candidate.value}"
        recentSightings.addLast(Sighting(key, nowMs))

        val hitCount = recentSightings.count { it.key == key }
        val confirmed = candidate.hasKeywordContext || hitCount >= requiredBareHits
        if (!confirmed) return null

        return if (candidate.unit == "MPH") {
            SpeedLimitSign.fromMph(
                limitMph = candidate.value,
                confidencePercent = candidate.confidencePercent,
                rawText = candidate.rawText
            )
        } else {
            SpeedLimitSign.fromKmh(
                limitKmh = candidate.value,
                confidencePercent = candidate.confidencePercent,
                rawText = candidate.rawText
            )
        }
    }

    fun clear() {
        recentSightings.clear()
    }
}

/**
 * CameraX [ImageAnalysis.Analyzer] running on-device ML Kit Latin OCR at a throttled cadence
 * to recognize roadside speed-limit signs in real time without hurting video recording performance.
 */
class SpeedLimitAnalyzer(
    private val isEnabledProvider: () -> Boolean,
    private val speedUnitProvider: () -> String,
    private val onSignDetected: (SpeedLimitSign) -> Unit,
    private val minIntervalMs: Long = 650L
) : ImageAnalysis.Analyzer {

    private val tag = "RydeCamTSR"
    private val consensusTracker = SignConsensusTracker()
    private val recognizer: TextRecognizer? = try {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    } catch (e: Exception) {
        Log.e(tag, "Failed to initialize ML Kit TextRecognizer", e)
        null
    }

    @Volatile
    private var lastAnalyzedMs: Long = 0L

    @Volatile
    private var isClosed: Boolean = false

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val nowMs = SystemClock.elapsedRealtime()
        val client = recognizer

        if (isClosed || client == null || !isEnabledProvider() || nowMs - lastAnalyzedMs < minIntervalMs) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        lastAnalyzedMs = nowMs
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val effectiveHeight = if (rotationDegrees == 90 || rotationDegrees == 270) {
            imageProxy.width
        } else {
            imageProxy.height
        }

        val inputImage = try {
            InputImage.fromMediaImage(mediaImage, rotationDegrees)
        } catch (e: Exception) {
            Log.w(tag, "Could not wrap frame for OCR", e)
            imageProxy.close()
            return
        }

        val speedUnit = speedUnitProvider()

        try {
            client.process(inputImage)
                .addOnSuccessListener { visionText ->
                    if (isClosed) return@addOnSuccessListener
                    val candidate = TrafficSignParser.extractBestCandidate(
                        visionText = visionText,
                        frameHeight = effectiveHeight,
                        preferredSpeedUnit = speedUnit
                    ) ?: return@addOnSuccessListener

                    val confirmed = consensusTracker.submit(candidate) ?: return@addOnSuccessListener
                    Log.i(tag, "TSR detected: ${confirmed.limitKmh} km/h / ${confirmed.limitMph} mph ('${candidate.rawText}', ${confirmed.confidencePercent}%)")
                    onSignDetected(confirmed)
                }
                .addOnFailureListener { e ->
                    Log.w(tag, "TSR OCR frame failed", e)
                }
                .addOnCompleteListener {
                    imageProxy.close()
                }
        } catch (e: Exception) {
            Log.w(tag, "TSR OCR dispatch failed", e)
            imageProxy.close()
        }
    }

    fun resetHistory() {
        consensusTracker.clear()
    }

    fun close() {
        isClosed = true
        consensusTracker.clear()
        try {
            recognizer?.close()
        } catch (_: Exception) {
        }
    }
}
