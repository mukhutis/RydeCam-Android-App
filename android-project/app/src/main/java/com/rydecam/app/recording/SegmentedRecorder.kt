package com.rydecam.app.recording

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import com.rydecam.app.camera.VideoResolution
import com.rydecam.app.config.RydeCamConfig
import com.rydecam.app.database.RecordingDao
import com.rydecam.app.database.RecordingEntity
import com.rydecam.app.location.GpsTelemetry
import com.rydecam.app.storage.StorageQuotaManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SegmentedRecorder(
    private val context: Context,
    private val recordingDao: RecordingDao,
    private val storageQuotaManager: StorageQuotaManager,
    private val rollingIncidentBuffer: RollingIncidentBuffer,
    private val gpsTrackRecorder: GpsTrackRecorder? = null,
    private val videoGpsBurnInProcessor: VideoGpsBurnInProcessor? = null,
    private val gpsOverlayEnabledProvider: () -> Boolean = { true },
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {
    private val tag = "RydeCamSegmentedRecorder"
    private val mutex = Mutex()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _currentSegmentDurationSec = MutableStateFlow(0)
    val currentSegmentDurationSec: StateFlow<Int> = _currentSegmentDurationSec.asStateFlow()

    private val _totalRecordingDurationSec = MutableStateFlow(0L)
    val totalRecordingDurationSec: StateFlow<Long> = _totalRecordingDurationSec.asStateFlow()

    private var activeRecordingJob: Job? = null
    private var tickerJob: Job? = null

    @Volatile
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeVideoRecording: Recording? = null
    private var finalizeDeferred: CompletableDeferred<Unit>? = null

    private var currentSegmentFile: File? = null
    private var segmentStartTimeMillis: Long = 0L
    private var segmentStartElapsedNanos: Long = 0L
    private var segmentLengthMinutes: Int = RydeCamConfig.SEGMENT_LENGTH_MINUTES
    private var selectedResolution: VideoResolution = VideoResolution.FHD_1080P
    private var isAudioEnabled: Boolean = false

    private val speedReadings = mutableListOf<Double>()
    private var currentTelemetry: GpsTelemetry = GpsTelemetry()

    fun getCurrentSegmentFilePath(): String? = currentSegmentFile?.absolutePath

    fun attachVideoCapture(capture: VideoCapture<Recorder>?) {
        videoCapture = capture
        if (capture != null && _isRecording.value && activeVideoRecording == null && currentSegmentFile != null) {
            startCameraRecordingForFile(currentSegmentFile!!)
        }
    }

    fun updateTelemetry(telemetry: GpsTelemetry) {
        currentTelemetry = telemetry
        if (_isRecording.value && telemetry.isGpsLocked && !telemetry.isSignalStale) {
            speedReadings.add(telemetry.speedKmh)
        }
    }

    suspend fun startRecording(
        segmentMinutes: Int = RydeCamConfig.SEGMENT_LENGTH_MINUTES,
        resolution: VideoResolution = VideoResolution.FHD_1080P,
        audioEnabled: Boolean = false
    ): Boolean = mutex.withLock {
        if (_isRecording.value) return true

        segmentLengthMinutes = segmentMinutes
        selectedResolution = resolution
        isAudioEnabled = audioEnabled

        val hasSpace = storageQuotaManager.ensureSpaceForNextSegment()
        if (!hasSpace) {
            Log.e(tag, "Cannot start recording: storage quota exceeded or disk full.")
            return false
        }

        _isRecording.value = true
        _totalRecordingDurationSec.value = 0L
        _currentSegmentDurationSec.value = 0
        speedReadings.clear()

        startNewSegment()
        startTicker()

        Log.i(tag, "RydeCam recording started ($segmentLengthMinutes min segments, ${resolution.label})")
        return true
    }

    suspend fun stopRecording() {
        mutex.withLock<Unit> {
            if (!_isRecording.value) return@withLock

            tickerJob?.cancel()
            activeRecordingJob?.cancel()

            finalizeCurrentSegment()

            _isRecording.value = false
            _currentSegmentDurationSec.value = 0
            Log.i(tag, "RydeCam recording stopped.")
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive && _isRecording.value) {
                delay(1000)
                _totalRecordingDurationSec.value += 1
                val segSec = _currentSegmentDurationSec.value + 1
                _currentSegmentDurationSec.value = segSec

                if (segSec >= (segmentLengthMinutes * 60)) {
                    rotateToNextSegment()
                }
            }
        }
    }

    private suspend fun rotateToNextSegment() {
        mutex.withLock<Unit> {
            if (!_isRecording.value) return@withLock
            Log.d(tag, "Segment length reached ($segmentLengthMinutes min). Rotating segment...")
            finalizeCurrentSegment()
            val hasSpace = storageQuotaManager.ensureSpaceForNextSegment()
            if (hasSpace && _isRecording.value) {
                startNewSegment()
            } else {
                Log.e(tag, "Storage space exhausted during rotation. Safely terminating recording.")
                tickerJob?.cancel()
                activeRecordingJob?.cancel()
                _isRecording.value = false
                _currentSegmentDurationSec.value = 0
            }
        }
    }

    private fun startNewSegment() {
        val dateFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        val timestamp = dateFormat.format(Date())
        val fileName = "RYDECAM_${timestamp}_${selectedResolution.name}.mp4"
        val storageDir = storageQuotaManager.getRecordingsDirectory()
        val file = File(storageDir, fileName)

        currentSegmentFile = file
        storageQuotaManager.setActiveRecordingPath(file.absolutePath)
        segmentStartTimeMillis = System.currentTimeMillis()
        segmentStartElapsedNanos = SystemClock.elapsedRealtimeNanos()
        gpsTrackRecorder?.markSegmentStart(
            startElapsedNanos = segmentStartElapsedNanos,
            startWallMillis = segmentStartTimeMillis,
            initialTelemetry = currentTelemetry
        )
        _currentSegmentDurationSec.value = 0
        speedReadings.clear()

        startCameraRecordingForFile(file)
        Log.d(tag, "Started writing segment: ${file.absolutePath}")
    }

    @SuppressLint("MissingPermission")
    private fun startCameraRecordingForFile(file: File) {
        val capture = videoCapture
        if (capture == null) {
            Log.w(tag, "CameraX VideoCapture not yet bound; tracking segment metadata until camera attaches.")
            return
        }

        try {
            activeVideoRecording?.stop()
        } catch (_: Exception) {
        }

        val deferred = CompletableDeferred<Unit>()
        finalizeDeferred = deferred

        val outputOptions = FileOutputOptions.Builder(file).build()
        val pendingRecording = capture.output.prepareRecording(context, outputOptions).apply {
            val hasAudioPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (isAudioEnabled && hasAudioPerm) {
                withAudioEnabled()
            }
        }

        try {
            activeVideoRecording = pendingRecording.start(ContextCompat.getMainExecutor(context)) { recordEvent ->
                when (recordEvent) {
                    is VideoRecordEvent.Start -> {
                        Log.d(tag, "CameraX MP4 recording started: ${file.name}")
                    }
                    is VideoRecordEvent.Finalize -> {
                        if (recordEvent.hasError()) {
                            Log.e(tag, "CameraX finalize error (${recordEvent.error}): ${recordEvent.cause?.message}")
                        } else {
                            Log.d(tag, "CameraX MP4 finalized cleanly: ${file.name}")
                        }
                        deferred.complete(Unit)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(tag, "Failed to start CameraX recording for ${file.name}", e)
            deferred.complete(Unit)
            activeVideoRecording = null
        }
    }

    private suspend fun finalizeCurrentSegment() {
        val file = currentSegmentFile ?: return

        val recording = activeVideoRecording
        val deferred = finalizeDeferred
        if (recording != null) {
            try {
                recording.stop()
                if (deferred != null) {
                    withTimeoutOrNull(5000L) {
                        deferred.await()
                    }
                }
            } catch (e: Exception) {
                Log.w(tag, "Error stopping CameraX recording cleanly", e)
            } finally {
                activeVideoRecording = null
                finalizeDeferred = null
            }
        }

        val startTime = segmentStartTimeMillis
        val startElapsedNanos = segmentStartElapsedNanos
        val endTime = System.currentTimeMillis()
        val endElapsedNanos = SystemClock.elapsedRealtimeNanos()
        val durationSec = ((endTime - startTime) / 1000).toInt().coerceAtLeast(1)

        val avgSpeed = if (speedReadings.isNotEmpty()) speedReadings.average() else currentTelemetry.speedKmh
        val maxSpeed = if (speedReadings.isNotEmpty()) speedReadings.maxOrNull() else currentTelemetry.speedKmh

        val estimatedBytes = durationSec.toLong() * (if (selectedResolution == VideoResolution.UHD_4K) 6_000_000L else 2_500_000L)
        val fileSizeBytes = if (file.exists() && file.length() > 0) file.length() else estimatedBytes

        val recordingEntity = RecordingEntity(
            filePath = file.absolutePath,
            fileName = file.name,
            fileSizeBytes = fileSizeBytes,
            startTimeMillis = startTime,
            endTimeMillis = endTime,
            durationSeconds = durationSec,
            resolution = selectedResolution.name,
            cameraLens = "BACK",
            isProtected = false,
            averageSpeedKmh = avgSpeed,
            maxSpeedKmh = maxSpeed,
            startLatitude = currentTelemetry.latitude,
            startLongitude = currentTelemetry.longitude,
            hasAudio = isAudioEnabled
        )

        val id = recordingDao.insertRecording(recordingEntity)
        val savedEntity = recordingEntity.copy(id = id)

        // Clear active file markers before handing off so incident clips can be moved immediately.
        currentSegmentFile = null
        storageQuotaManager.setActiveRecordingPath(null)

        val finalEntity = rollingIncidentBuffer.onSegmentFinalized(savedEntity)
        storageQuotaManager.refreshStats()

        // Enqueue asynchronous frame-synced GPS burn-in so rotation continues immediately.
        if (gpsOverlayEnabledProvider() && file.exists() && file.length() > 0L && videoGpsBurnInProcessor != null) {
            val trackSnapshot = gpsTrackRecorder?.snapshotForWindow(startElapsedNanos, endElapsedNanos) ?: emptyList()
            videoGpsBurnInProcessor.enqueueBurnIn(
                recordingId = finalEntity.id,
                segmentStartElapsedNanos = startElapsedNanos,
                segmentStartWallMillis = startTime,
                samples = trackSnapshot
            )
        }

        Log.i(tag, "Finalized segment: ${finalEntity.fileName} -> ${finalEntity.filePath} ($durationSec sec, ${fileSizeBytes / 1024 / 1024} MB)")
    }
}
