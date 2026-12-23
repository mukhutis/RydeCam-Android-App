package com.rydecam.app.recording

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.Recorder
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.hypot

enum class RearLensStrategy {
    LOGICAL_ZOOM_ULTRAWIDE,
    STANDALONE_ULTRAWIDE,
    PHYSICAL_ULTRAWIDE,
    MAIN_REAR
}

data class SelectedRearCamera(
    val selector: CameraSelector,
    val strategy: RearLensStrategy,
    val initialZoomRatio: Float = 1.0f,
    val physicalCameraId: String? = null,
    val label: String = "1.0x",
    val fallbackStandaloneSelector: CameraSelector? = null,
    val fallbackStandaloneLabel: String? = null
) {
    val isUltraWide: Boolean
        get() = strategy != RearLensStrategy.MAIN_REAR
}

private const val TAG = "RearCameraSelector"
private const val ULTRA_WIDE_ZOOM_THRESHOLD = 0.92f
private const val MIN_ULTRA_WIDE_DIAGONAL_FOV_DEG = 90.0
private const val MIN_FOV_ADVANTAGE_OVER_MAIN_DEG = 8.0
private const val MAX_ULTRA_WIDE_EQUIV_FOCAL_MM = 20.5

/**
 * Selects the rear ultra-wide camera when available, otherwise falls back to the main rear camera.
 *
 * Detection order (covering Pixel, Samsung 0.6x, OnePlus, Xiaomi, Motorola, etc.):
 * 1. Standalone rear camera in [ProcessCameraProvider.getAvailableCameraInfos] (kept as fallback
 *    if logical multi-camera zoom < 0.92x fails at runtime).
 * 2. Logical back camera with zoom ratio < 0.92x (applied after CameraState.OPEN with retry).
 * 3. Standalone video-capable rear camera detected via CameraInfo.intrinsicZoomRatio, diagonal FOV,
 *    or 35mm-equivalent focal length.
 * 4. Physical ultra-wide camera ID inside the logical back camera (API 28+ via Camera2Interop).
 * 5. Main rear camera ([CameraSelector.DEFAULT_BACK_CAMERA]) at 1.0x zoom.
 */
@OptIn(ExperimentalCamera2Interop::class)
fun selectPreferredRearCamera(
    context: Context,
    provider: ProcessCameraProvider
): SelectedRearCamera {
    val availableInfos = provider.availableCameraInfos
    val defaultBackInfo = try {
        CameraSelector.DEFAULT_BACK_CAMERA.filter(availableInfos).firstOrNull()
    } catch (_: IllegalArgumentException) {
        null
    }

    val defaultBackId = defaultBackInfo?.let { safeCameraId(it) }
    val mainDiagonalFov = defaultBackInfo?.let { computeDiagonalFovDegrees(it) }
    val mainEquivFocalMm = defaultBackInfo?.let { compute35mmEquivalentFocalMm(it) }
    val logicalMinZoom = defaultBackInfo?.let { readMinZoomRatio(it) }

    logAvailableCameras(context, availableInfos, defaultBackInfo)

    val standaloneUltraWide = findStandaloneUltraWideCandidate(
        availableInfos = availableInfos,
        defaultBackId = defaultBackId,
        mainDiagonalFov = mainDiagonalFov,
        mainEquivFocalMm = mainEquivFocalMm
    )

    // Prefer logical multi-camera zoom (e.g., 0.5x / 0.6x) when advertised, because CameraX keeps
    // EIS, HDR, and VideoCapture stabilized cleanly on logical cameras. Keep any standalone UW
    // candidate so MainRecordingScreen can automatically switch to it if setZoomRatio() is rejected.
    if (defaultBackInfo != null && logicalMinZoom != null && logicalMinZoom < ULTRA_WIDE_ZOOM_THRESHOLD) {
        val label = formatZoomLabel(logicalMinZoom)
        Log.i(TAG, "Selected logical rear camera with ultra-wide zoom=$label (id=$defaultBackId)")
        return SelectedRearCamera(
            selector = CameraSelector.DEFAULT_BACK_CAMERA,
            strategy = RearLensStrategy.LOGICAL_ZOOM_ULTRAWIDE,
            initialZoomRatio = logicalMinZoom,
            label = label,
            fallbackStandaloneSelector = standaloneUltraWide?.selector,
            fallbackStandaloneLabel = standaloneUltraWide?.label
        )
    }

    if (standaloneUltraWide != null) {
        Log.i(TAG, "Selected standalone rear ultra-wide camera: ${standaloneUltraWide.label}")
        return standaloneUltraWide
    }

    // API 28+: check physical cameras embedded in the logical back camera (common on Samsung/OnePlus
    // where logical zoom reports 1.0x minZoomRatio and the 0.6x lens is not a standalone CameraInfo).
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && defaultBackInfo != null && defaultBackId != null) {
        val physicalUw = findPhysicalUltraWideCameraId(
            context = context,
            defaultBackInfo = defaultBackInfo,
            defaultBackId = defaultBackId,
            mainDiagonalFov = mainDiagonalFov,
            mainEquivFocalMm = mainEquivFocalMm
        )
        if (physicalUw != null) {
            val label = physicalUw.estimatedZoom?.let { formatZoomLabel(it) } ?: "UW"
            Log.i(
                TAG,
                "Selected physical ultra-wide camera id=${physicalUw.physicalId} " +
                    "(diagFOV=${physicalUw.diagonalFov?.let { "%.1f°".format(it) } ?: "?"}) inside logical id=$defaultBackId"
            )
            return SelectedRearCamera(
                selector = CameraSelector.DEFAULT_BACK_CAMERA,
                strategy = RearLensStrategy.PHYSICAL_ULTRAWIDE,
                initialZoomRatio = 1.0f,
                physicalCameraId = physicalUw.physicalId,
                label = label
            )
        }
    }

    Log.i(TAG, "No ultra-wide rear camera detected up front; binding main rear camera (id=$defaultBackId)")
    return SelectedRearCamera(
        selector = CameraSelector.DEFAULT_BACK_CAMERA,
        strategy = RearLensStrategy.MAIN_REAR,
        initialZoomRatio = 1.0f,
        label = "1.0x"
    )
}

fun formatZoomLabel(zoomRatio: Float): String {
    return if (zoomRatio < 0.99f) {
        String.format(java.util.Locale.US, "%.1fx", zoomRatio)
    } else {
        "1.0x"
    }
}

@OptIn(ExperimentalCamera2Interop::class)
private fun findStandaloneUltraWideCandidate(
    availableInfos: List<CameraInfo>,
    defaultBackId: String?,
    mainDiagonalFov: Double?,
    mainEquivFocalMm: Double?
): SelectedRearCamera? {
    var bestId: String? = null
    var bestScore = Double.NEGATIVE_INFINITY
    var bestLabel = "UW"

    for (info in availableInfos) {
        val camera2Info = try {
            Camera2CameraInfo.from(info)
        } catch (_: Exception) {
            continue
        }

        val lensFacing = camera2Info.getCameraCharacteristic(CameraCharacteristics.LENS_FACING)
        if (lensFacing != CameraCharacteristics.LENS_FACING_BACK) continue

        val cameraId = camera2Info.cameraId
        if (cameraId == defaultBackId) continue

        val capabilities = camera2Info.getCameraCharacteristic(
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES
        )
        val isBackwardCompatible = capabilities == null || capabilities.contains(
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE
        )
        if (!isBackwardCompatible) continue

        val supportedQualities = try {
            Recorder.getVideoCapabilities(info).getSupportedQualities(DynamicRange.SDR)
        } catch (_: Exception) {
            emptyList()
        }
        if (supportedQualities.isEmpty()) continue

        val intrinsicZoom = safeIntrinsicZoomRatio(info)
        val diagonalFov = computeDiagonalFovDegrees(info)
        val equivFocalMm = compute35mmEquivalentFocalMm(info)

        val isIntrinsicUltraWide = intrinsicZoom != null && intrinsicZoom > 0.1f && intrinsicZoom < ULTRA_WIDE_ZOOM_THRESHOLD
        val isFovUltraWide = diagonalFov != null &&
            diagonalFov >= MIN_ULTRA_WIDE_DIAGONAL_FOV_DEG &&
            (mainDiagonalFov == null || diagonalFov >= mainDiagonalFov + MIN_FOV_ADVANTAGE_OVER_MAIN_DEG)
        val isFocalUltraWide = equivFocalMm != null &&
            equivFocalMm <= MAX_ULTRA_WIDE_EQUIV_FOCAL_MM &&
            (mainEquivFocalMm == null || equivFocalMm <= mainEquivFocalMm - 3.0)

        if (!isIntrinsicUltraWide && !isFovUltraWide && !isFocalUltraWide) continue

        val score = when {
            diagonalFov != null -> diagonalFov
            equivFocalMm != null -> 180.0 - equivFocalMm
            intrinsicZoom != null -> 100.0 / intrinsicZoom.toDouble()
            else -> 0.0
        }

        if (score > bestScore) {
            bestScore = score
            bestId = cameraId
            bestLabel = when {
                isIntrinsicUltraWide && intrinsicZoom != null -> formatZoomLabel(intrinsicZoom)
                equivFocalMm != null && mainEquivFocalMm != null && mainEquivFocalMm > 0.0 ->
                    formatZoomLabel((equivFocalMm / mainEquivFocalMm).toFloat().coerceIn(0.4f, 0.9f))
                else -> "UW"
            }
        }
    }

    val targetId = bestId ?: return null
    val selector = CameraSelector.Builder()
        .requireLensFacing(CameraSelector.LENS_FACING_BACK)
        .addCameraFilter { infos ->
            infos.filter { info -> safeCameraId(info) == targetId }
        }
        .build()

    return SelectedRearCamera(
        selector = selector,
        strategy = RearLensStrategy.STANDALONE_ULTRAWIDE,
        initialZoomRatio = 1.0f,
        label = bestLabel
    )
}

private data class PhysicalUltraWideCandidate(
    val physicalId: String,
    val diagonalFov: Double?,
    val estimatedZoom: Float?
)

@OptIn(ExperimentalCamera2Interop::class)
private fun findPhysicalUltraWideCameraId(
    context: Context,
    defaultBackInfo: CameraInfo,
    defaultBackId: String,
    mainDiagonalFov: Double?,
    mainEquivFocalMm: Double?
): PhysicalUltraWideCandidate? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null

    val cameraManager = try {
        context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    } catch (_: Exception) {
        null
    }

    // Collect candidate physical IDs from both CameraX 1.4 physicalCameraInfos and Camera2 CameraCharacteristics.
    val candidateIds = linkedSetOf<String>()
    val physicalInfoById = mutableMapOf<String, CameraInfo>()
    try {
        for (pInfo in defaultBackInfo.physicalCameraInfos) {
            val pid = safeCameraId(pInfo) ?: continue
            candidateIds.add(pid)
            physicalInfoById[pid] = pInfo
        }
    } catch (_: Exception) {
    }

    try {
        val logicalChars = cameraManager?.getCameraCharacteristics(defaultBackId)
        logicalChars?.physicalCameraIds?.forEach { pid ->
            if (!pid.isNullOrBlank()) candidateIds.add(pid)
        }
    } catch (_: Exception) {
    }

    var best: PhysicalUltraWideCandidate? = null
    var bestScore = Double.NEGATIVE_INFINITY

    for (pid in candidateIds) {
        val pInfo = physicalInfoById[pid]
        val chars = try {
            cameraManager?.getCameraCharacteristics(pid)
        } catch (_: Exception) {
            null
        }

        val intrinsicZoom = pInfo?.let { safeIntrinsicZoomRatio(it) }
        val diagFov = chars?.let { computeDiagonalFovFromChars(it) }
            ?: pInfo?.let { computeDiagonalFovDegrees(it) }
        val equivFocalMm = chars?.let { compute35mmEquivalentFocalFromChars(it) }
            ?: pInfo?.let { compute35mmEquivalentFocalMm(it) }

        val isIntrinsicUw = intrinsicZoom != null && intrinsicZoom > 0.1f && intrinsicZoom < ULTRA_WIDE_ZOOM_THRESHOLD
        val isFovUw = diagFov != null &&
            diagFov >= MIN_ULTRA_WIDE_DIAGONAL_FOV_DEG &&
            (mainDiagonalFov == null || diagFov >= mainDiagonalFov + MIN_FOV_ADVANTAGE_OVER_MAIN_DEG)
        val isFocalUw = equivFocalMm != null &&
            equivFocalMm <= MAX_ULTRA_WIDE_EQUIV_FOCAL_MM &&
            (mainEquivFocalMm == null || equivFocalMm <= mainEquivFocalMm - 3.0)

        Log.d(
            TAG,
            "Physical camera id=$pid under logical=$defaultBackId: " +
                "intrinsic=$intrinsicZoom, diagFOV=${diagFov?.let { "%.1f°".format(it) }}, " +
                "equiv=${equivFocalMm?.let { "%.1fmm".format(it) }}, isUW=${isIntrinsicUw || isFovUw || isFocalUw}"
        )

        if (!isIntrinsicUw && !isFovUw && !isFocalUw) continue

        val score = when {
            diagFov != null -> diagFov
            equivFocalMm != null -> 180.0 - equivFocalMm
            intrinsicZoom != null -> 100.0 / intrinsicZoom.toDouble()
            else -> 0.0
        }

        if (score > bestScore) {
            bestScore = score
            val estimatedZoom = when {
                isIntrinsicUw && intrinsicZoom != null -> intrinsicZoom
                equivFocalMm != null && mainEquivFocalMm != null && mainEquivFocalMm > 0.0 ->
                    (equivFocalMm / mainEquivFocalMm).toFloat().coerceIn(0.4f, 0.9f)
                else -> null
            }
            best = PhysicalUltraWideCandidate(pid, diagFov, estimatedZoom)
        }
    }

    return best
}

@OptIn(ExperimentalCamera2Interop::class)
private fun logAvailableCameras(
    context: Context,
    availableInfos: List<CameraInfo>,
    defaultBackInfo: CameraInfo?
) {
    try {
        val defaultId = defaultBackInfo?.let { safeCameraId(it) }
        for (info in availableInfos) {
            val id = safeCameraId(info)
            val facing = Camera2CameraInfo.from(info).getCameraCharacteristic(CameraCharacteristics.LENS_FACING)
            val minZoom = readMinZoomRatio(info)
            val intrinsic = safeIntrinsicZoomRatio(info)
            val diagFov = computeDiagonalFovDegrees(info)
            val equiv = compute35mmEquivalentFocalMm(info)
            val qualities = try {
                Recorder.getVideoCapabilities(info).getSupportedQualities(DynamicRange.SDR).size
            } catch (_: Exception) {
                -1
            }
            Log.d(
                TAG,
                "CameraX id=$id defaultBack=${id == defaultId} facing=$facing minZoom=$minZoom " +
                    "intrinsic=$intrinsic diagFOV=${diagFov?.let { "%.1f°".format(it) }} " +
                    "equiv=${equiv?.let { "%.1fmm".format(it) }} sdrQualities=$qualities"
            )
        }
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        if (cm != null) {
            Log.d(TAG, "CameraManager cameraIdList=${cm.cameraIdList.joinToString()}")
        }
    } catch (_: Exception) {
    }
}

@OptIn(ExperimentalCamera2Interop::class)
private fun readMinZoomRatio(cameraInfo: CameraInfo): Float? {
    val zoomStateMin = cameraInfo.zoomState.value?.minZoomRatio
    if (zoomStateMin != null && zoomStateMin > 0f && zoomStateMin < ULTRA_WIDE_ZOOM_THRESHOLD) {
        return zoomStateMin
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val rangeLower = try {
            Camera2CameraInfo.from(cameraInfo)
                .getCameraCharacteristic(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
                ?.lower
        } catch (_: Exception) {
            null
        }
        if (rangeLower != null && rangeLower > 0f) {
            return rangeLower
        }
    }
    return zoomStateMin
}

private fun safeIntrinsicZoomRatio(cameraInfo: CameraInfo): Float? {
    return try {
        val ratio = cameraInfo.intrinsicZoomRatio
        if (ratio > 0f && !ratio.isNaN()) ratio else null
    } catch (_: Exception) {
        null
    }
}

@OptIn(ExperimentalCamera2Interop::class)
private fun computeDiagonalFovDegrees(cameraInfo: CameraInfo): Double? {
    return try {
        val c2 = Camera2CameraInfo.from(cameraInfo)
        val sensorSize = c2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) ?: return null
        val focalLengths = c2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS) ?: return null
        val minFocal = focalLengths.filter { it > 0f }.minOrNull() ?: return null
        val diagMm = hypot(sensorSize.width.toDouble(), sensorSize.height.toDouble())
        if (diagMm <= 0.0) return null
        2.0 * atan(diagMm / (2.0 * minFocal.toDouble())) * (180.0 / PI)
    } catch (_: Exception) {
        null
    }
}

@OptIn(ExperimentalCamera2Interop::class)
private fun compute35mmEquivalentFocalMm(cameraInfo: CameraInfo): Double? {
    return try {
        val c2 = Camera2CameraInfo.from(cameraInfo)
        val sensorSize = c2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) ?: return null
        val focalLengths = c2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS) ?: return null
        val minFocal = focalLengths.filter { it > 0f }.minOrNull() ?: return null
        val diagMm = hypot(sensorSize.width.toDouble(), sensorSize.height.toDouble())
        if (diagMm <= 0.0) return null
        minFocal.toDouble() * (43.2666153 / diagMm)
    } catch (_: Exception) {
        null
    }
}

private fun computeDiagonalFovFromChars(chars: CameraCharacteristics): Double? {
    val sensorSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) ?: return null
    val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS) ?: return null
    val minFocal = focalLengths.filter { it > 0f }.minOrNull() ?: return null
    val diagMm = hypot(sensorSize.width.toDouble(), sensorSize.height.toDouble())
    if (diagMm <= 0.0) return null
    return 2.0 * atan(diagMm / (2.0 * minFocal.toDouble())) * (180.0 / PI)
}

private fun compute35mmEquivalentFocalFromChars(chars: CameraCharacteristics): Double? {
    val sensorSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) ?: return null
    val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS) ?: return null
    val minFocal = focalLengths.filter { it > 0f }.minOrNull() ?: return null
    val diagMm = hypot(sensorSize.width.toDouble(), sensorSize.height.toDouble())
    if (diagMm <= 0.0) return null
    return minFocal.toDouble() * (43.2666153 / diagMm)
}

@OptIn(ExperimentalCamera2Interop::class)
private fun safeCameraId(cameraInfo: CameraInfo): String? {
    return try {
        Camera2CameraInfo.from(cameraInfo).cameraId
    } catch (_: Exception) {
        null
    }
}
