package com.rydecam.app.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.util.Log
import android.view.OrientationEventListener
import android.view.Surface
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.Preview
import androidx.camera.core.ZoomState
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
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideocamOff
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import com.rydecam.app.RydeCamApplication
import com.rydecam.app.recording.DashcamRecordingService
import com.rydecam.app.recording.RearLensStrategy
import com.rydecam.app.recording.formatZoomLabel
import com.rydecam.app.recording.selectPreferredRearCamera
import com.rydecam.app.settings.UserPreferences
import com.rydecam.app.ui.MainActivity
import com.rydecam.app.ui.theme.AccentAmber
import com.rydecam.app.ui.theme.HudCyan
import com.rydecam.app.ui.theme.RecRed
import com.rydecam.app.ui.theme.RydeCamBlack
import com.rydecam.app.ui.theme.RydeCamSurface
import com.rydecam.app.ui.theme.SpeedometerGreen
import com.rydecam.app.ui.theme.TextMuted
import kotlinx.coroutines.delay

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

    val isRecording = service?.segmentedRecorder?.isRecording?.collectAsState()?.value ?: false
    val totalSec = service?.segmentedRecorder?.totalRecordingDurationSec?.collectAsState()?.value ?: 0L
    val telemetry = service?.gpsSpeedProvider?.telemetry?.collectAsState()?.value ?: com.rydecam.app.location.GpsTelemetry()
    val gForce = service?.incidentDetector?.currentGForce?.collectAsState()?.value ?: 1.0f

    var showStopConfirmation by remember { mutableStateOf(false) }
    var cameraErrorText by remember { mutableStateOf<String?>(null) }
    var activeLensLabel by remember { mutableStateOf("1.0x") }
    var activePreview by remember { mutableStateOf<Preview?>(null) }
    var activeVideoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    val currentTargetRotation = remember { mutableIntStateOf(getDisplayRotation(activity)) }
    val configuration = LocalConfiguration.current
    var navComingSoonTick by remember { mutableIntStateOf(0) }
    var showNavComingSoon by remember { mutableStateOf(false) }
    var landscapeHintTick by remember { mutableIntStateOf(0) }
    var showLandscapeHint by remember { mutableStateOf(false) }
    val lastKnownPortrait = remember { mutableStateOf<Boolean?>(null) }
    var batteryPercent by remember { mutableStateOf<Int?>(null) }
    val showLowBatteryBanner = batteryPercent != null && batteryPercent!! <= 20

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
                            provider.unbindAll()
                            provider.bindToLifecycle(activity, standaloneFallback, fallbackPreview, fallbackVideo)
                            activePreview = fallbackPreview
                            activeVideoCapture = fallbackVideo
                            activeLensLabel = standaloneLabel ?: "UW"
                            Log.i("MainRecordingScreen", "Switched to standalone ultra-wide fallback: $activeLensLabel")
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
                    var activeStrategy = selectedCamera.strategy

                    provider.unbindAll()
                    val boundCamera = try {
                        provider.bindToLifecycle(
                            activity,
                            selectedCamera.selector,
                            preview,
                            videoCapture
                        )
                    } catch (e: Exception) {
                        if (selectedCamera.strategy != RearLensStrategy.MAIN_REAR) {
                            Log.w("MainRecordingScreen", "Ultra-wide bind failed (${selectedCamera.strategy}); falling back to main rear camera", e)
                            activeStrategy = RearLensStrategy.MAIN_REAR
                            preview = buildPreview(null)
                            videoCapture = buildVideoCapture()
                            provider.unbindAll()
                            provider.bindToLifecycle(
                                activity,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                videoCapture
                            )
                        } else {
                            throw e
                        }
                    }

                    activePreview = preview
                    activeVideoCapture = videoCapture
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
                    cameraErrorText = "Camera unavailable: ${e.localizedMessage ?: "hardware error"}"
                }
            }, ContextCompat.getMainExecutor(activity))
        } else {
            activeVideoCapture = null
        }

        onDispose {
            disposed = true
            clearObservers()
            try {
                boundProvider?.unbindAll()
            } catch (_: Exception) {
            }
            activePreview = null
            activeVideoCapture = null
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
                        contentDescription = "Camera permission needed",
                        tint = AccentAmber,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "CAMERA & GPS PERMISSION REQUIRED",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Grant camera and location permissions to preview live road video and record segments.",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onRequestPermissions,
                        colors = ButtonDefaults.buttonColors(containerColor = HudCyan)
                    ) {
                        Text("Grant Permissions", color = Color.Black, fontWeight = FontWeight.Bold)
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
                        text = if (isRecording) "REC" else "STANDBY",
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
                            color = HudCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Icon(
                        imageVector = if (prefs.audioRecordingEnabled) Icons.Default.Mic else Icons.Default.MicOff,
                        contentDescription = "Microphone",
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
                val totalGb = storageStats.quotaBytes.toDouble() / (1024 * 1024 * 1024)
                val remainingMin = storageStats.estimatedRemainingSeconds / 60

                Text(
                    text = String.format("STORAGE: %.1f / %.0f GB (FIFO)", usedGb, totalGb),
                    color = TextMuted,
                    fontSize = 11.sp
                )
                Text(
                    text = "REMAINING: ~${remainingMin / 60}h ${remainingMin % 60}m",
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { storageStats.usagePercentage },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                color = if (storageStats.usagePercentage > 0.9f) AccentAmber else HudCyan,
                trackColor = Color.White.copy(alpha = 0.1f)
            )
        }

        // TOP BANNERS (stacked cleanly so they never overlap)
        if (showLowBatteryBanner || showNavComingSoon || showLandscapeHint) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 92.dp, start = 20.dp, end = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
                            contentDescription = "Low battery",
                            tint = RecRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Battery low (${batteryPercent}%) — plug in to a power source after safely stopping the car",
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
                            text = "Coming soon",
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
                            text = "Use RydeCam with your phone in Landscape orientation for optimal use",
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
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = telemetry.getDisplaySpeed(prefs.speedUnit),
                        color = SpeedometerGreen,
                        fontSize = 82.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = (-2).sp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = telemetry.getDisplaySpeedUnit(prefs.speedUnit),
                        color = SpeedometerGreen.copy(alpha = 0.8f),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                ) {
                    Text(
                        text = "TRIP: ${telemetry.getDisplayDistance(prefs.speedUnit)} ${telemetry.getDisplayDistanceUnit(prefs.speedUnit)}",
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
                        text = if (telemetry.isGpsLocked && !telemetry.isSignalStale) "GPS LOCKED" else "ACQUIRING GPS...",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = String.format("G-FORCE: %.2f G", gForce),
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
                    label = "NAV",
                    tint = HudCyan,
                    isActive = showNavComingSoon,
                    onClick = { navComingSoonTick++ }
                )

                DockIconButton(
                    icon = Icons.Default.Security,
                    label = "LOCK",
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
                                    putExtra(DashcamRecordingService.EXTRA_SEGMENT_MINUTES, prefs.segmentLengthMinutes)
                                    putExtra(DashcamRecordingService.EXTRA_AUDIO_ENABLED, prefs.audioRecordingEnabled)
                                }
                                ContextCompat.startForegroundService(activity, intent)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = "Record",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }

                DockIconButton(
                    icon = Icons.Default.Folder,
                    label = "CLIPS",
                    tint = Color.White,
                    onClick = onOpenLibrary
                )

                DockIconButton(
                    icon = Icons.Default.Settings,
                    label = "SETUP",
                    tint = TextMuted,
                    onClick = onOpenSettings
                )
            }
        }

        if (showStopConfirmation) {
            AlertDialog(
                onDismissRequest = { showStopConfirmation = false },
                title = { Text("Stop RydeCam Recording?") },
                text = { Text("Are you sure you want to stop continuous dashcam recording? Video footage will not be preserved while stopped.") },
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
                        Text("Stop Recording")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showStopConfirmation = false }) {
                        Text("Keep Recording")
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
