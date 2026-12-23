package com.rydecam.app.recording

import android.hardware.camera2.CameraCharacteristics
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

data class SelectedRearCamera(
    val selector: CameraSelector,
    val initialZoomRatio: Float = 1.0f,
    val isUltraWide: Boolean = false
)

private const val TAG = "RearCameraSelector"
private const val ULTRA_WIDE_ZOOM_THRESHOLD = 0.9f
private const val MIN_ULTRA_WIDE_DIAGONAL_FOV_DEG = 95.0
private const val MIN_FOV_ADVANTAGE_OVER_MAIN_DEG = 12.0

/**
 * Selects the rear ultra-wide camera when available, otherwise falls back to the main rear camera.
 *
 * Strategy:
 * 1. Prefer the default logical back camera with zoom ratio < 0.9x (used by Pixel, modern Samsung,
 *    OnePlus, etc.), which keeps CameraX stabilization, HDR, and VideoCapture working cleanly.
 * 2. Otherwise inspect standalone rear cameras via Camera2 characteristics and select the widest
 *    video-capable lens with a true ultra-wide diagonal FOV (avoiding macro/depth lenses).
 * 3. Fall back to [CameraSelector.DEFAULT_BACK_CAMERA] at 1.0x zoom.
 */
@OptIn(ExperimentalCamera2Interop::class)
fun selectPreferredRearCamera(provider: ProcessCameraProvider): SelectedRearCamera {
    val availableInfos = provider.availableCameraInfos
    val defaultBackInfo = try {
        CameraSelector.DEFAULT_BACK_CAMERA.filter(availableInfos).firstOrNull()
    } catch (_: IllegalArgumentException) {
        null
    }

    if (defaultBackInfo != null) {
        val minZoomRatio = readMinZoomRatio(defaultBackInfo)
        if (minZoomRatio != null && minZoomRatio < ULTRA_WIDE_ZOOM_THRESHOLD) {
            Log.i(TAG, "Using logical rear camera at ultra-wide zoom ratio ${minZoomRatio}x")
            return SelectedRearCamera(
                selector = CameraSelector.DEFAULT_BACK_CAMERA,
                initialZoomRatio = minZoomRatio,
                isUltraWide = true
            )
        }
    }

    val defaultBackId = defaultBackInfo?.let { safeCameraId(it) }
    val mainDiagonalFov = defaultBackInfo?.let { computeDiagonalFovDegrees(it) }

    var bestCameraId: String? = null
    var bestDiagonalFov = 0.0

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

        val diagonalFov = computeDiagonalFovDegrees(info) ?: continue
        val clearlyWiderThanMain = mainDiagonalFov == null ||
            diagonalFov >= mainDiagonalFov + MIN_FOV_ADVANTAGE_OVER_MAIN_DEG

        if (diagonalFov >= MIN_ULTRA_WIDE_DIAGONAL_FOV_DEG &&
            clearlyWiderThanMain &&
            diagonalFov > bestDiagonalFov
        ) {
            bestDiagonalFov = diagonalFov
            bestCameraId = cameraId
        }
    }

    if (bestCameraId != null) {
        val targetId = bestCameraId
        val ultraWideSelector = CameraSelector.Builder()
            .requireLensFacing(CameraSelector.LENS_FACING_BACK)
            .addCameraFilter { infos ->
                infos.filter { info -> safeCameraId(info) == targetId }
            }
            .build()
        Log.i(TAG, "Using standalone rear ultra-wide camera id=$targetId (diagFOV=${"%.1f".format(bestDiagonalFov)}°)")
        return SelectedRearCamera(
            selector = ultraWideSelector,
            initialZoomRatio = 1.0f,
            isUltraWide = true
        )
    }

    Log.i(TAG, "Ultra-wide rear camera not found; using main rear camera")
    return SelectedRearCamera(
        selector = CameraSelector.DEFAULT_BACK_CAMERA,
        initialZoomRatio = 1.0f,
        isUltraWide = false
    )
}

@OptIn(ExperimentalCamera2Interop::class)
private fun readMinZoomRatio(cameraInfo: CameraInfo): Float? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    return try {
        Camera2CameraInfo.from(cameraInfo)
            .getCameraCharacteristic(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
            ?.lower
    } catch (_: Exception) {
        null
    }
}

@OptIn(ExperimentalCamera2Interop::class)
private fun computeDiagonalFovDegrees(cameraInfo: CameraInfo): Double? {
    return try {
        val camera2Info = Camera2CameraInfo.from(cameraInfo)
        val sensorSize = camera2Info.getCameraCharacteristic(
            CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE
        ) ?: return null
        val focalLengths = camera2Info.getCameraCharacteristic(
            CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS
        ) ?: return null
        val minFocalLength = focalLengths.filter { it > 0f }.minOrNull() ?: return null
        val diagonalMm = hypot(sensorSize.width.toDouble(), sensorSize.height.toDouble())
        if (diagonalMm <= 0.0) return null
        2.0 * atan(diagonalMm / (2.0 * minFocalLength.toDouble())) * (180.0 / PI)
    } catch (_: Exception) {
        null
    }
}

@OptIn(ExperimentalCamera2Interop::class)
private fun safeCameraId(cameraInfo: CameraInfo): String? {
    return try {
        Camera2CameraInfo.from(cameraInfo).cameraId
    } catch (_: Exception) {
        null
    }
}
