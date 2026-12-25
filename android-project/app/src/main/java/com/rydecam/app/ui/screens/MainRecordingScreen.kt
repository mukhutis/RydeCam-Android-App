package com.rydecam.app.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.util.Log
import android.util.Size
import android.view.OrientationEventListener
import android.view.Surface
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.ZoomState
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import com.rydecam.app.R
import com.rydecam.app.RydeCamApplication
import com.rydecam.app.audio.SpeedAlertPlayer
import com.rydecam.app.recording.DashcamRecordingService
import com.rydecam.app.recording.RearLensStrategy
import com.rydecam.app.recording.formatZoomLabel
import com.rydecam.app.recording.selectPreferredRearCamera
import com.rydecam.app.settings.UserPreferences
import com.rydecam.app.tsr.SpeedLimitAnalyzer
import com.rydecam.app.tsr.SpeedLimitSign
import com.rydecam.app.ui.MainActivity
import androidx.compose.material3.MaterialTheme
import com.rydecam.app.ui.theme.AccentAmber
import com.rydecam.app.ui.theme.HudCyan
import com.rydecam.app.ui.theme.RecRed
import com.rydecam.app.ui.theme.RydeCamBlack
import com.rydecam.app.ui.theme.RydeCamSurface
import com.rydecam.app.ui.theme.SpeedometerGreen
import com.rydecam.app.ui.theme.TextMuted
import java.util.concurrent.Executors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MainRecordingScreen(
    activity: MainActivity,
    service: DashcamRecordingService?,
    hasCameraPermission: Boolean,
    onRequestPermissions: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLibrary: () -> Unit
) {
    val app = RydeCamApplication.instance
    val prefs by app.preferencesRepository.userPreferencesFlow.collectAsState(initial = UserPreferences())
    val storageStats by app.storageQuotaManager.storageStats.collectAsState()
    val hudAccent = MaterialTheme.colorScheme.secondary
    val speedAccent = MaterialTheme.colorScheme.tertiary

    val isRecording = service?.segmentedRecorder?.isRecording?.collectAsState()?.value ?: false
    val totalSec = service?.segmentedRecorder?.totalRecordingDurationSec?.collectAsState()?.value ?: 0L
    val telemetry = service?.gpsSpeedProvider?.telemetry?.collectAsState()?.value ?: com.rydecam.app.location.GpsTelemetry()
    val gForce = service?.incidentDetector?.currentGForce?.collectAsState()?.value ?: 1.0f

    val scope = rememberCoroutineScope()
    val latestPrefs by rememberUpdatedState(prefs)

    var showStopConfirmation by remember { mutableStateOf(false) }
    var cameraErrorText by remember { mutableStateOf<String?>(null) }
    var activeLensLabel by remember { mutableStateOf("1.0x") }
    var activePreview by remember { mutableStateOf<Preview?>(null) }
    var activeVideoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var activeImageAnalysis by remember { mutableStateOf<ImageAnalysis?>(null) }
    var tsrAnalyzerActive by remember { mutableStateOf(false) }
    var detectedSpeedLimit by remember { mutableStateOf<SpeedLimitSign?>(null) }
    var tsrDetectionNotice by remember { mutableStateOf<String?>(null) }
    var tsrNoticeTick by remember { mutableIntStateOf(0) }
    val currentTargetRotation = remember { mutableIntStateOf(getDisplayRotation(activity)) }
    val configuration = LocalConfiguration.current
    var navComingSoonTick by remember { mutableIntStateOf(0) }
    var showNavComingSoon by remember { mutableStateOf(false) }
    var landscapeHintTick by remember { mutableIntStateOf(0) }
    var showLandscapeHint by remember { mutableStateOf(false) }
    val lastKnownPortrait = remember { mutableStateOf<Boolean?>(null) }
    var batteryPercent by remember { mutableStateOf<Int?>(null) }
    val showLowBatteryBanner = batteryPercent != null && batteryPercent!! <= 20

    val isMph = SpeedLimitSign.isMphUnit(prefs.speedUnit)
    val speedUnitLabel = telemetry.getDisplaySpeedUnit(prefs.speedUnit)
    val currentNumericSpeed = if (isMph) telemetry.speedMph else telemetry.speedKmh
    val activeSpeedLimitDisplay = detectedSpeedLimit?.getDisplayLimit(prefs.speedUnit)
    val isOverSpeed = prefs.speedLimitAlertEnabled &&
        activeSpeedLimitDisplay != null &&
        telemetry.isGpsLocked &&
        !telemetry.isSignalStale &&
        currentNumericSpeed > activeSpeedLimitDisplay + prefs.speedLimitTolerance
    val overspeedAmount = if (activeSpeedLimitDisplay != null) {
        (currentNumericSpeed - activeSpeedLimitDisplay).toInt().coerceAtLeast(0)
    } else {
        0
    }

    val handleCycleSpeedLimit: () -> Unit = {
        val kmhCycle = listOf(30, 40, 50, 60, 70, 80, 90, 100, 110)
        val mphCycle = listOf(20, 25, 30, 35, 45, 50, 55, 65, 70)
        val nextSign = if (isMph) {
            val curIdx = mphCycle.indexOf(detectedSpeedLimit?.limitMph ?: -1)
            val nextMph = mphCycle[(curIdx + 1) % mphCycle.size]
            SpeedLimitSign.fromMph(nextMph, confidencePercent = 100, source = SpeedLimitSign.SOURCE_MANUAL)
        } else {
            val curIdx = kmhCycle.indexOf(detectedSpeedLimit?.limitKmh ?: -1)
            val nextKmh = kmhCycle[(curIdx + 1) % kmhCycle.size]
            SpeedLimitSign.fromKmh(nextKmh, confidencePercent = 100, source = SpeedLimitSign.SOURCE_MANUAL)
        }
        detectedSpeedLimit = nextSign
        val label = nextSign.getDisplayLimit(prefs.speedUnit)
        tsrDetectionNotice = activity.getString(R.string.main_tsr_set_manual, label, speedUnitLabel)
        tsrNoticeTick++
        if (prefs.speedLimitBeepEnabled) {
            SpeedAlertPlayer.playSignDetectedChime(activity)
        }
    }

    DisposableEffect(activity) {
        fun updateBatteryFromIntent(intent: Intent?) {
            if (intent == null) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) {
                batteryPercent = (level * 100) / scale
            }
        }

        val batteryReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                updateBatteryFromIntent(intent)
            }
        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val initialSticky = ContextCompat.registerReceiver(
            activity,
            batteryReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        updateBatteryFromIntent(initialSticky)

        onDispose {
            try {
                activity.unregisterReceiver(batteryReceiver)
            } catch (_: Exception) {
            }
        }
    }

    fun handlePortraitState(isPortrait: Boolean) {
        val previous = lastKnownPortrait.value
        lastKnownPortrait.value = isPortrait
        if (isPortrait) {
            if (previous == null || previous == false) {
                landscapeHintTick++
            }
        } else {
            showLandscapeHint = false
        }
    }

    LaunchedEffect(navComingSoonTick) {
        if (navComingSoonTick > 0) {
            showNavComingSoon = true
            delay(3000L)
            showNavComingSoon = false
        }
    }

    LaunchedEffect(landscapeHintTick) {
        if (landscapeHintTick > 0) {
            showLandscapeHint = true
            delay(3000L)
            showLandscapeHint = false
        }
    }

    LaunchedEffect(tsrNoticeTick) {
        if (tsrNoticeTick > 0) {
            delay(3500L)
            tsrDetectionNotice = null
        }
    }

    LaunchedEffect(isOverSpeed, prefs.speedLimitBeepEnabled) {
        if (isOverSpeed && prefs.speedLimitBeepEnabled) {
            while (true) {
                SpeedAlertPlayer.playOverspeedChime(activity, force = false)
                delay(2600L)
            }
        }
    }

    val previewView = remember(activity) {
        PreviewView(activity).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    // Track display orientation changes (covers launch, emulators, and system auto-rotate changes)
    // without overwriting physical sensor orientation on camera rebind.
    LaunchedEffect(configuration.orientation) {
        val displayRotation = getDisplayRotation(activity)
        currentTargetRotation.intValue = displayRotation
        activePreview?.targetRotation = displayRotation
        activeVideoCapture?.targetRotation = displayRotation
        activeImageAnalysis?.targetRotation = displayRotation
        handlePortraitState(isPortraitRotation(displayRotation))
    }

    // Track physical device orientation even when configChanges prevents Activity recreation
    // or when Android's auto-rotate toggle is turned off.
    DisposableEffect(activity) {
        val orientationListener = object : OrientationEventListener(activity) {
            override fun onOrientationChanged(orientation: Int) {
                val mappedRotation = mapSensorOrientationToSurfaceRotation(
                    orientation = orientation,
                    currentRotation = currentTargetRotation.intValue
                )
                if (mappedRotation != currentTargetRotation.intValue) {
                    currentTargetRotation.intValue = mappedRotation
                    activePreview?.targetRotation = mappedRotation
                    activeVideoCapture?.targetRotation = mappedRotation
                    activeImageAnalysis?.targetRotation = mappedRotation
                    handlePortraitState(isPortraitRotation(mappedRotation))
                }
            }
        }
        if (orientationListener.canDetectOrientation()) {
            orientationListener.enable()
        }
        onDispose {
            orientationListener.disable()
        }
    }

    // Bind native CameraX Preview + VideoCapture directly for full resolution, frame rate, and stability.
    // Defaults to the ultra-wide rear camera (logical zoom < 0.92x, standalone UW lens, or physical UW ID),
    // applies zoom reliably after CameraState.OPEN, and falls back cleanly to the main rear camera.
    // GPS speed & coordinates are permanently burned into finalized frames by VideoGpsBurnInProcessor (Media3 Transformer).
    DisposableEffect(hasCameraPermission, prefs.videoResolution) {
        var disposed = false
        var boundProvider: ProcessCameraProvider? = null
        var zoomLiveData: LiveData<ZoomState>? = null
        var zoomObserver: Observer<ZoomState>? = null
        var cameraStateLiveData: LiveData<CameraState>? = null
        var cameraStateObserver: Observer<CameraState>? = null
        val tsrExecutor = Executors.newSingleThreadExecutor()
        val tsrAnalyzer = SpeedLimitAnalyzer(
            isEnabledProvider = { latestPrefs.speedLimitAlertEnabled },
            speedUnitProvider = { latestPrefs.speedUnit },
            onSignDetected = { sign ->
                activity.runOnUiThread {
                    if (disposed || !latestPrefs.speedLimitAlertEnabled) return@runOnUiThread
                    val current = detectedSpeedLimit
                    if (current != null &&
                        current.source == SpeedLimitSign.SOURCE_OPTICAL_TSR &&
                        current.limitKmh == sign.limitKmh &&
                        current.limitMph == sign.limitMph
                    ) {
                        return@runOnUiThread
                    }
                    if (current != null &&
                        current.source == SpeedLimitSign.SOURCE_MANUAL &&
                        current.limitKmh == sign.limitKmh &&
                        current.limitMph == sign.limitMph
                    ) {
                        detectedSpeedLimit = sign
                        return@runOnUiThread
                    }
                    detectedSpeedLimit = sign
                    val activeUnit = latestPrefs.speedUnit
                    val displayVal = sign.getDisplayLimit(activeUnit)
                    val displayUnit = activity.getString(
                        if (SpeedLimitSign.isMphUnit(activeUnit)) R.string.unit_mph else R.string.unit_kmh
                    )
                    tsrDetectionNotice = activity.getString(R.string.main_tsr_detected, displayVal, displayUnit)
                    tsrNoticeTick++
                    if (latestPrefs.speedLimitBeepEnabled) {
                        SpeedAlertPlayer.playSignDetectedChime(activity)
                    }
                }
            }
        )

        fun clearObservers() {
            zoomObserver?.let { obs ->
                try {
                    zoomLiveData?.removeObserver(obs)
                } catch (_: Exception) {
                }
            }
            zoomObserver = null
            zoomLiveData = null
            cameraStateObserver?.let { obs ->
                try {
                    cameraStateLiveData?.removeObserver(obs)
                } catch (_: Exception) {
                }
            }
            cameraStateObserver = null
            cameraStateLiveData = null
        }

        fun buildPreview(physicalCameraId: String?): Preview =
            buildRearPreview(previewView, physicalCameraId, currentTargetRotation.intValue)

        fun buildVideoCapture(): VideoCapture<Recorder> {
            val targetQuality = if (prefs.videoResolution == "4K") Quality.UHD else Quality.FHD
            val qualitySelector = QualitySelector.fromOrderedList(
                listOf(targetQuality, Quality.FHD, Quality.HD),
                FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
            )
            val recorder = Recorder.Builder()
                .setQualitySelector(qualitySelector)
                .build()
            return VideoCapture.withOutput(recorder).apply {
                targetRotation = currentTargetRotation.intValue
            }
        }

        fun buildImageAnalysis(): ImageAnalysis {
            val resolutionSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(
                        Size(640, 480),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )
                )
                .build()
            return ImageAnalysis.Builder()
                .setResolutionSelector(resolutionSelector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setTargetRotation(currentTargetRotation.intValue)
                .build()
                .apply {
                    setAnalyzer(tsrExecutor, tsrAnalyzer)
                }
        }

        fun bindWithOptionalTsr(
            provider: ProcessCameraProvider,
            selector: CameraSelector,
            preview: Preview,
            videoCapture: VideoCapture<Recorder>,
            analysis: ImageAnalysis
        ): Pair<Camera, Boolean> {
            return try {
                val cam = provider.bindToLifecycle(activity, selector, preview, videoCapture, analysis)
                Pair(cam, true)
            } catch (analysisErr: Exception) {
                Log.w("MainRecordingScreen", "ImageAnalysis surface combination unsupported; binding Preview + VideoCapture without live TSR", analysisErr)
                provider.unbindAll()
                val cam = provider.bindToLifecycle(activity, selector, preview, videoCapture)
                Pair(cam, false)
            }
        }

        fun applyZoomWithVerification(
            camera: Camera,
            provider: ProcessCameraProvider,
            targetZoom: Float,
            standaloneFallback: CameraSelector?,
            standaloneLabel: String?
        ) {
            val mainExecutor = ContextCompat.getMainExecutor(activity)
            val future = camera.cameraControl.setZoomRatio(targetZoom)
            future.addListener({
                if (disposed) return@addListener
                try {
                    future.get()
                    activeLensLabel = formatZoomLabel(targetZoom)
                    Log.i("MainRecordingScreen", "Ultra-wide zoom ratio applied: $targetZoom")
                } catch (e: Exception) {
                    Log.w("MainRecordingScreen", "setZoomRatio($targetZoom) rejected", e)
                    if (standaloneFallback != null) {
                        try {
                            clearObservers()
                            val fallbackPreview = buildPreview(null)
                            val fallbackVideo = buildVideoCapture()
                            val fallbackAnalysis = buildImageAnalysis()
                            provider.unbindAll()
                            val (_, hasTsr) = bindWithOptionalTsr(
                                provider = provider,
                                selector = standaloneFallback,
                                preview = fallbackPreview,
                                videoCapture = fallbackVideo,
                                analysis = fallbackAnalysis
                            )
                            activePreview = fallbackPreview
                            activeVideoCapture = fallbackVideo
                            activeImageAnalysis = if (hasTsr) fallbackAnalysis else null
                            tsrAnalyzerActive = hasTsr
                            activeLensLabel = standaloneLabel ?: "UW"
                            Log.i("MainRecordingScreen", "Switched to standalone ultra-wide fallback: $activeLensLabel (TSR=$hasTsr)")
                        } catch (bindErr: Exception) {
                            Log.w("MainRecordingScreen", "Standalone ultra-wide fallback bind failed", bindErr)
                        }
                    }
                }
            }, mainExecutor)
        }

        if (hasCameraPermission) {
            val cameraProviderFuture = ProcessCameraProvider.getInstance(activity)
            cameraProviderFuture.addListener({
                if (disposed) return@addListener
                try {
                    val provider = cameraProviderFuture.get()
                    boundProvider = provider

                    val selectedCamera = selectPreferredRearCamera(activity, provider)
                    var preview = buildPreview(selectedCamera.physicalCameraId)
                    var videoCapture = buildVideoCapture()
                    var imageAnalysis = buildImageAnalysis()
                    var activeStrategy = selectedCamera.strategy

                    provider.unbindAll()
                    val (boundCamera, hasTsr) = try {
                        bindWithOptionalTsr(
                            provider = provider,
                            selector = selectedCamera.selector,
                            preview = preview,
                            videoCapture = videoCapture,
                            analysis = imageAnalysis
                        )
                    } catch (e: Exception) {
                        if (selectedCamera.strategy != RearLensStrategy.MAIN_REAR) {
                            Log.w("MainRecordingScreen", "Ultra-wide bind failed (${selectedCamera.strategy}); falling back to main rear camera", e)
                            activeStrategy = RearLensStrategy.MAIN_REAR
                            preview = buildPreview(null)
                            videoCapture = buildVideoCapture()
                            imageAnalysis = buildImageAnalysis()
                            provider.unbindAll()
                            bindWithOptionalTsr(
                                provider = provider,
                                selector = CameraSelector.DEFAULT_BACK_CAMERA,
                                preview = preview,
                                videoCapture = videoCapture,
                                analysis = imageAnalysis
                            )
                        } else {
                            throw e
                        }
                    }

                    activePreview = preview
                    activeVideoCapture = videoCapture
                    activeImageAnalysis = if (hasTsr) imageAnalysis else null
                    tsrAnalyzerActive = hasTsr
                    activeLensLabel = when (activeStrategy) {
                        RearLensStrategy.STANDALONE_ULTRAWIDE,
                        RearLensStrategy.PHYSICAL_ULTRAWIDE -> selectedCamera.label
                        RearLensStrategy.LOGICAL_ZOOM_ULTRAWIDE -> "1.0x"
                        RearLensStrategy.MAIN_REAR -> "1.0x"
                    }
                    cameraErrorText = null

                    // Apply ultra-wide zoom immediately AND again once CameraState.Type.OPEN fires,
                    // because Samsung/Pixel/OnePlus devices can ignore setZoomRatio() sent during OPENING.
                    val needsLogicalZoom = activeStrategy == RearLensStrategy.LOGICAL_ZOOM_ULTRAWIDE
                    val targetZoom = if (needsLogicalZoom) selectedCamera.initialZoomRatio else null
                    var zoomAppliedAfterOpen = false

                    val stateData = boundCamera.cameraInfo.cameraState
                    val stateObs = Observer<CameraState> { state ->
                        if (disposed || state.type != CameraState.Type.OPEN || zoomAppliedAfterOpen) return@Observer
                        val liveMin = boundCamera.cameraInfo.zoomState.value?.minZoomRatio
                        val resolvedTarget = when {
                            targetZoom != null && liveMin != null && liveMin < 0.92f -> maxOf(targetZoom, liveMin)
                            targetZoom != null -> targetZoom
                            liveMin != null && liveMin < 0.92f -> liveMin
                            else -> null
                        }
                        if (resolvedTarget != null && resolvedTarget < 0.92f) {
                            zoomAppliedAfterOpen = true
                            applyZoomWithVerification(
                                camera = boundCamera,
                                provider = provider,
                                targetZoom = resolvedTarget,
                                standaloneFallback = selectedCamera.fallbackStandaloneSelector,
                                standaloneLabel = selectedCamera.fallbackStandaloneLabel
                            )
                        }
                    }
                    cameraStateLiveData = stateData
                    cameraStateObserver = stateObs
                    stateData.observe(activity, stateObs)

                    val zData = boundCamera.cameraInfo.zoomState
                    val zObs = Observer<ZoomState> { zState ->
                        if (disposed) return@Observer
                        if (activeStrategy == RearLensStrategy.LOGICAL_ZOOM_ULTRAWIDE ||
                            activeStrategy == RearLensStrategy.MAIN_REAR
                        ) {
                            if (zState.zoomRatio < 0.92f) {
                                activeLensLabel = formatZoomLabel(zState.zoomRatio)
                            } else if (!zoomAppliedAfterOpen && zState.minZoomRatio < 0.92f &&
                                stateData.value?.type == CameraState.Type.OPEN
                            ) {
                                zoomAppliedAfterOpen = true
                                applyZoomWithVerification(
                                    camera = boundCamera,
                                    provider = provider,
                                    targetZoom = zState.minZoomRatio,
                                    standaloneFallback = selectedCamera.fallbackStandaloneSelector,
                                    standaloneLabel = selectedCamera.fallbackStandaloneLabel
                                )
                            } else if (activeStrategy == RearLensStrategy.MAIN_REAR) {
                                activeLensLabel = "1.0x"
                            }
                        }
                    }
                    zoomLiveData = zData
                    zoomObserver = zObs
                    zData.observe(activity, zObs)

                    if (targetZoom != null && targetZoom < 0.92f) {
                        applyZoomWithVerification(
                            camera = boundCamera,
                            provider = provider,
                            targetZoom = targetZoom,
                            standaloneFallback = selectedCamera.fallbackStandaloneSelector,
                            standaloneLabel = selectedCamera.fallbackStandaloneLabel
                        )
                    }
                } catch (e: Exception) {
                    Log.e("MainRecordingScreen", "CameraX bind failed", e)
                    cameraErrorText = activity.getString(
                        R.string.main_camera_error,
                        e.localizedMessage ?: activity.getString(R.string.main_camera_error_hardware)
                    )
                }
            }, ContextCompat.getMainExecutor(activity))
        } else {
            activeVideoCapture = null
        }

        onDispose {
            disposed = true
            clearObservers()
            tsrAnalyzer.close()
            try {
                boundProvider?.unbindAll()
            } catch (_: Exception) {
            }
            tsrExecutor.shutdown()
            activePreview = null
            activeVideoCapture = null
            activeImageAnalysis = null
            tsrAnalyzerActive = false
        }
    }

    LaunchedEffect(service, activeVideoCapture) {
        service?.segmentedRecorder?.attachVideoCapture(activeVideoCapture)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "rec_blink")
    val recAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isRecording) 0.2f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RydeCamBlack)
    ) {
        if (hasCameraPermission) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
            if (cameraErrorText != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 96.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.75f))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = cameraErrorText ?: "",
                        color = AccentAmber,
                        fontSize = 11.sp
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF0F172A), Color(0xFF020617))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(20.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.VideocamOff,
                        contentDescription = stringResource(R.string.main_permission_icon_desc),
                        tint = AccentAmber,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.main_permission_title),
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.main_permission_desc),
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onRequestPermissions,
                        colors = ButtonDefaults.buttonColors(containerColor = HudCyan)
                    ) {
                        Text(
                            stringResource(R.string.main_permission_grant),
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // HUD TOP BAR
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent)
                    )
                )
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .alpha(if (isRecording) recAlpha else 0.4f)
                            .clip(CircleShape)
                            .background(if (isRecording) RecRed else TextMuted)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(if (isRecording) R.string.main_status_rec else R.string.main_status_standby),
                        color = if (isRecording) RecRed else TextMuted,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    val min = totalSec / 60
                    val sec = totalSec % 60
                    Text(
                        text = String.format("%02d:%02d", min, sec),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = activeLensLabel,
                            color = if (activeLensLabel != "1.0x") SpeedometerGreen else TextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = prefs.videoResolution,
                            color = hudAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                when {
                                    prefs.speedLimitAlertEnabled && tsrAnalyzerActive -> HudCyan.copy(alpha = 0.2f)
                                    prefs.speedLimitAlertEnabled -> AccentAmber.copy(alpha = 0.18f)
                                    else -> Color.White.copy(alpha = 0.10f)
                                }
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = stringResource(
                                when {
                                    prefs.speedLimitAlertEnabled && tsrAnalyzerActive -> R.string.main_tsr_active
                                    prefs.speedLimitAlertEnabled -> R.string.main_tsr_unavailable
                                    else -> R.string.main_tsr_off
                                }
                            ),
                            color = when {
                                prefs.speedLimitAlertEnabled && tsrAnalyzerActive -> HudCyan
                                prefs.speedLimitAlertEnabled -> AccentAmber
                                else -> TextMuted
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Icon(
                        imageVector = if (prefs.audioRecordingEnabled) Icons.Default.Mic else Icons.Default.MicOff,
                        contentDescription = stringResource(R.string.main_mic_desc),
                        tint = if (prefs.audioRecordingEnabled) SpeedometerGreen else TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val usedGb = storageStats.usedBytes.toDouble() / (1024 * 1024 * 1024)
                val totalGb = storageStats.effectiveQuotaBytes.toDouble() / (1024 * 1024 * 1024)
                val remainingMin = storageStats.estimatedRemainingSeconds / 60

                Text(
                    text = stringResource(R.string.main_storage_usage, usedGb, totalGb),
                    color = TextMuted,
                    fontSize = 11.sp
                )
                Text(
                    text = stringResource(R.string.main_storage_remaining, remainingMin / 60, remainingMin % 60),
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { storageStats.usagePercentage },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                color = if (storageStats.usagePercentage > 0.9f) AccentAmber else hudAccent,
                trackColor = Color.White.copy(alpha = 0.1f)
            )
        }

        // TOP BANNERS (stacked cleanly so they never overlap)
        if (showLowBatteryBanner || isOverSpeed || tsrDetectionNotice != null || showNavComingSoon || showLandscapeHint) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 92.dp, start = 20.dp, end = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isOverSpeed) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF7F1D1D).copy(alpha = 0.94f))
                            .border(1.5.dp, RecRed, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = stringResource(R.string.main_overspeed_icon_desc),
                            tint = Color(0xFFFCA5A5),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(
                                R.string.main_overspeed_banner,
                                overspeedAmount,
                                speedUnitLabel,
                                activeSpeedLimitDisplay ?: 0
                            ),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (prefs.speedLimitBeepEnabled) Color.Black.copy(alpha = 0.35f)
                                    else Color.Black.copy(alpha = 0.55f)
                                )
                                .border(
                                    1.dp,
                                    if (prefs.speedLimitBeepEnabled) AccentAmber else TextMuted,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable {
                                    scope.launch {
                                        app.preferencesRepository.updateSpeedLimitBeepEnabled(!prefs.speedLimitBeepEnabled)
                                    }
                                }
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (prefs.speedLimitBeepEnabled) {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                },
                                contentDescription = stringResource(R.string.main_overspeed_beep_toggle_desc),
                                tint = if (prefs.speedLimitBeepEnabled) AccentAmber else TextMuted,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = stringResource(
                                    if (prefs.speedLimitBeepEnabled) R.string.main_overspeed_beep
                                    else R.string.main_overspeed_mute
                                ),
                                color = if (prefs.speedLimitBeepEnabled) AccentAmber else TextMuted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (tsrDetectionNotice != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF083344).copy(alpha = 0.92f))
                            .border(1.dp, HudCyan.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = null,
                            tint = HudCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = tsrDetectionNotice ?: "",
                            color = Color(0xFFCCFBF1),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (showLowBatteryBanner) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF450A0A).copy(alpha = 0.94f))
                            .border(1.dp, RecRed, RoundedCornerShape(12.dp))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.BatteryAlert,
                            contentDescription = stringResource(R.string.main_low_battery_desc),
                            tint = RecRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.main_low_battery_banner, batteryPercent ?: 0),
                            color = Color(0xFFFCA5A5),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                if (showNavComingSoon) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.9f))
                            .border(1.dp, HudCyan.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Map,
                            contentDescription = null,
                            tint = HudCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.main_nav_coming_soon),
                            color = HudCyan,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (showLandscapeHint) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.9f))
                            .border(1.dp, AccentAmber.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.ScreenRotation,
                            contentDescription = null,
                            tint = AccentAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.main_landscape_hint),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // SPEEDOMETER HUD CENTER
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 40.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (prefs.speedLimitAlertEnabled && prefs.trafficSide == "LEFT") {
                        SpeedLimitSignBadge(
                            displayLimit = activeSpeedLimitDisplay,
                            isOverSpeed = isOverSpeed,
                            source = detectedSpeedLimit?.source,
                            isScanning = tsrAnalyzerActive,
                            onClick = handleCycleSpeedLimit
                        )
                        Spacer(modifier = Modifier.width(18.dp))
                    }

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = telemetry.getDisplaySpeed(prefs.speedUnit),
                            color = if (isOverSpeed) RecRed else speedAccent,
                            fontSize = 82.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = (-2).sp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = telemetry.getDisplaySpeedUnit(prefs.speedUnit),
                            color = (if (isOverSpeed) RecRed else speedAccent).copy(alpha = 0.85f),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )
                    }

                    if (prefs.speedLimitAlertEnabled && prefs.trafficSide != "LEFT") {
                        Spacer(modifier = Modifier.width(18.dp))
                        SpeedLimitSignBadge(
                            displayLimit = activeSpeedLimitDisplay,
                            isOverSpeed = isOverSpeed,
                            source = detectedSpeedLimit?.source,
                            isScanning = tsrAnalyzerActive,
                            onClick = handleCycleSpeedLimit
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.main_trip_distance,
                            telemetry.getDisplayDistance(prefs.speedUnit),
                            telemetry.getDisplayDistanceUnit(prefs.speedUnit)
                        ),
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (telemetry.isGpsLocked && !telemetry.isSignalStale) SpeedometerGreen else RecRed)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (telemetry.isGpsLocked && !telemetry.isSignalStale) R.string.main_gps_locked
                            else R.string.main_gps_acquiring
                        ),
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.main_gforce, gForce),
                        color = if (gForce > 2.0f) AccentAmber else TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // BOTTOM CONTROL DOCK
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f))
                    )
                )
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockIconButton(
                    icon = Icons.Default.Map,
                    label = stringResource(R.string.main_dock_nav),
                    tint = HudCyan,
                    isActive = showNavComingSoon,
                    onClick = { navComingSoonTick++ }
                )

                DockIconButton(
                    icon = Icons.Default.Security,
                    label = stringResource(R.string.main_dock_lock),
                    tint = AccentAmber,
                    isProminent = true,
                    onClick = {
                        service?.incidentDetector?.triggerManualLock()
                    }
                )

                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(if (isRecording) RecRed else Color(0xFF22C55E))
                        .clickable {
                            if (isRecording) {
                                showStopConfirmation = true
                            } else if (!hasCameraPermission) {
                                onRequestPermissions()
                            } else {
                                val intent = Intent(activity, DashcamRecordingService::class.java).apply {
                                    action = DashcamRecordingService.ACTION_START_RECORDING
                                    putExtra(DashcamRecordingService.EXTRA_IS_4K, prefs.videoResolution == "4K")
                                    putExtra(DashcamRecordingService.EXTRA_AUDIO_ENABLED, prefs.audioRecordingEnabled)
                                }
                                ContextCompat.startForegroundService(activity, intent)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.main_dock_record_desc),
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }

                DockIconButton(
                    icon = Icons.Default.Folder,
                    label = stringResource(R.string.main_dock_clips),
                    tint = Color.White,
                    onClick = onOpenLibrary
                )

                DockIconButton(
                    icon = Icons.Default.Settings,
                    label = stringResource(R.string.main_dock_settings),
                    tint = TextMuted,
                    onClick = onOpenSettings
                )
            }
        }

        if (showStopConfirmation) {
            AlertDialog(
                onDismissRequest = { showStopConfirmation = false },
                title = { Text(stringResource(R.string.main_stop_dialog_title)) },
                text = { Text(stringResource(R.string.main_stop_dialog_message)) },
                confirmButton = {
                    Button(
                        onClick = {
                            showStopConfirmation = false
                            val intent = Intent(activity, DashcamRecordingService::class.java).apply {
                                action = DashcamRecordingService.ACTION_STOP_RECORDING
                            }
                            activity.startService(intent)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RecRed)
                    ) {
                        Text(stringResource(R.string.main_stop_dialog_confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showStopConfirmation = false }) {
                        Text(stringResource(R.string.main_stop_dialog_dismiss))
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalCamera2Interop::class)
private fun buildRearPreview(
    previewView: PreviewView,
    physicalCameraId: String?,
    targetRotation: Int
): Preview {
    val builder = Preview.Builder()
        .setTargetRotation(targetRotation)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && physicalCameraId != null) {
        Camera2Interop.Extender(builder).setPhysicalCameraId(physicalCameraId)
    }
    return builder.build().apply {
        surfaceProvider = previewView.surfaceProvider
    }
}

private fun getDisplayRotation(activity: MainActivity): Int {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        activity.display?.rotation ?: Surface.ROTATION_0
    } else {
        @Suppress("DEPRECATION")
        activity.windowManager.defaultDisplay?.rotation ?: Surface.ROTATION_0
    }
}

private fun isPortraitRotation(rotation: Int): Boolean {
    return rotation == Surface.ROTATION_0 || rotation == Surface.ROTATION_180
}

/**
 * Maps physical OrientationEventListener degrees to Android Surface rotation constants
 * using a deadband around the 45° diagonals to prevent flipping on bumpy road mounts.
 */
private fun mapSensorOrientationToSurfaceRotation(
    orientation: Int,
    currentRotation: Int
): Int {
    if (orientation == OrientationEventListener.ORIENTATION_UNKNOWN) return currentRotation
    return when {
        orientation <= 30 || orientation >= 330 -> Surface.ROTATION_0
        orientation in 60..120 -> Surface.ROTATION_270
        orientation in 150..210 -> Surface.ROTATION_180
        orientation in 240..300 -> Surface.ROTATION_90
        else -> currentRotation
    }
}

@Composable
fun DockIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    isProminent: Boolean = false,
    isActive: Boolean = false,
    onClick: () -> Unit
) {
    val bgColor = when {
        isActive -> tint.copy(alpha = 0.25f)
        isProminent -> AccentAmber.copy(alpha = 0.2f)
        else -> RydeCamSurface
    }
    val borderColor = when {
        isActive -> tint
        isProminent -> AccentAmber
        else -> Color.White.copy(alpha = 0.15f)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(bgColor)
                .border(
                    width = if (isActive) 1.5.dp else 1.dp,
                    color = borderColor,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SpeedLimitSignBadge(
    displayLimit: Int?,
    isOverSpeed: Boolean,
    source: String?,
    isScanning: Boolean,
    onClick: () -> Unit
) {
    val pulseTransition = rememberInfiniteTransition(label = "tsr_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 450),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tsr_pulse_alpha"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(66.dp)
                .clip(CircleShape)
                .background(if (displayLimit != null) Color.White else Color.Black.copy(alpha = 0.65f))
                .border(
                    width = if (isOverSpeed) 6.dp else 5.dp,
                    color = when {
                        isOverSpeed -> RecRed.copy(alpha = pulseAlpha)
                        displayLimit != null -> Color(0xFFDC2626)
                        isScanning -> HudCyan.copy(alpha = 0.7f)
                        else -> TextMuted.copy(alpha = 0.6f)
                    },
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = displayLimit?.toString() ?: stringResource(R.string.common_unknown_speed),
                color = if (displayLimit != null) Color.Black else Color.White.copy(alpha = 0.75f),
                fontSize = if (displayLimit != null && displayLimit >= 100) 20.sp else 24.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = stringResource(
                when {
                    source == SpeedLimitSign.SOURCE_MANUAL -> R.string.main_tsr_badge_manual
                    displayLimit != null -> R.string.main_tsr_badge_ai
                    isScanning -> R.string.main_tsr_badge_scanning
                    else -> R.string.main_tsr_badge_tap_set
                }
            ),
            color = when {
                source == SpeedLimitSign.SOURCE_MANUAL -> AccentAmber
                isOverSpeed -> RecRed
                else -> HudCyan
            },
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp
        )
    }
}
