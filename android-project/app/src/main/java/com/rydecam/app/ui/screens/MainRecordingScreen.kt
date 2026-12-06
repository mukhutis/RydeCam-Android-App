package com.rydecam.app.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.GeolocationPermissions
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.rydecam.app.RydeCamApplication
import com.rydecam.app.navigation.NavigationCompanionManager
import com.rydecam.app.recording.DashcamRecordingService
import com.rydecam.app.settings.UserPreferences
import com.rydecam.app.ui.MainActivity
import com.rydecam.app.ui.theme.AccentAmber
import com.rydecam.app.ui.theme.HudCyan
import com.rydecam.app.ui.theme.RecRed
import com.rydecam.app.ui.theme.RydeCamBlack
import com.rydecam.app.ui.theme.RydeCamSurface
import com.rydecam.app.ui.theme.SpeedometerGreen
import com.rydecam.app.ui.theme.TextMuted

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MainRecordingScreen(
    activity: MainActivity,
    service: DashcamRecordingService?,
    hasCameraPermission: Boolean,
    isInSplitScreen: Boolean,
    launchedNavPackages: Set<String>,
    activeSplitNavPackage: String?,
    onSetExternalNavLaunching: () -> Unit,
    onActivateSplitNav: (String) -> Unit,
    onExitSplitNav: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenNavigationCompanion: () -> Unit
) {
    val app = RydeCamApplication.instance
    val prefs by app.preferencesRepository.userPreferencesFlow.collectAsState(initial = UserPreferences())
    val storageStats by app.storageQuotaManager.storageStats.collectAsState()
    val navManager = remember(activity) { NavigationCompanionManager(activity) }

    val isRecording = service?.segmentedRecorder?.isRecording?.collectAsState()?.value ?: false
    val totalSec = service?.segmentedRecorder?.totalRecordingDurationSec?.collectAsState()?.value ?: 0L
    val telemetry = service?.gpsSpeedProvider?.telemetry?.collectAsState()?.value ?: com.rydecam.app.location.GpsTelemetry()
    val gForce = service?.incidentDetector?.currentGForce?.collectAsState()?.value ?: 1.0f

    var showStopConfirmation by remember { mutableStateOf(false) }
    var cameraErrorText by remember { mutableStateOf<String?>(null) }
    var activeVideoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var navStatusBanner by remember { mutableStateOf<String?>(null) }

    val isNavSplitVisible = activeSplitNavPackage != null

    LaunchedEffect(navStatusBanner) {
        if (navStatusBanner != null) {
            kotlinx.coroutines.delay(3000L)
            navStatusBanner = null
        }
    }

    fun resolveNavUrl(packageName: String): String {
        val lat = telemetry.latitude
        val lng = telemetry.longitude
        val hasFix = telemetry.isGpsLocked && lat != 0.0 && lng != 0.0
        return when (packageName) {
            "com.google.android.apps.maps" -> if (hasFix) {
                "https://www.google.com/maps/@$lat,$lng,15z"
            } else {
                "https://www.google.com/maps"
            }
            "com.waze" -> if (hasFix) {
                "https://www.waze.com/live-map?ll=$lat%2C$lng&zoom=15"
            } else {
                "https://www.waze.com/live-map"
            }
            "com.here.app.maps" -> if (hasFix) {
                "https://wego.here.com/?map=$lat,$lng,15,normal"
            } else {
                "https://wego.here.com"
            }
            else -> if (hasFix) {
                "https://www.openstreetmap.org/#map=15/$lat/$lng"
            } else {
                "https://www.openstreetmap.org"
            }
        }
    }

    // One persistent WebView per launched companion package so multiple apps retain live background state
    val webViewsByPackage = remember { mutableStateMapOf<String, WebView>() }

    fun getOrCreateWebView(packageName: String): WebView {
        return webViewsByPackage[packageName] ?: WebView(activity).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                setGeolocationEnabled(true)
                cacheMode = WebSettings.LOAD_DEFAULT
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val scheme = request?.url?.scheme?.lowercase() ?: ""
                    return !(scheme == "http" || scheme == "https")
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onGeolocationPermissionsShowPrompt(
                    origin: String?,
                    callback: GeolocationPermissions.Callback?
                ) {
                    val granted = ContextCompat.checkSelfPermission(
                        activity,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED ||
                        ContextCompat.checkSelfPermission(
                            activity,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                    callback?.invoke(origin, granted, false)
                }
            }
            loadUrl(resolveNavUrl(packageName))
            webViewsByPackage[packageName] = this
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewsByPackage.values.forEach { wv ->
                try {
                    (wv.parent as? ViewGroup)?.removeView(wv)
                    wv.destroy()
                } catch (_: Exception) {
                }
            }
            webViewsByPackage.clear()
        }
    }

    fun handleNavToggle() {
        if (activeSplitNavPackage != null) {
            val activeName = navManager.getAppDisplayName(activeSplitNavPackage)
            onExitSplitNav()
            navStatusBanner = "$activeName hidden in background"
        } else {
            val targetPkg = prefs.companionNavPackage
            val targetName = navManager.getAppDisplayName(targetPkg)
            val wasInBg = launchedNavPackages.contains(targetPkg)
            onActivateSplitNav(targetPkg)
            navStatusBanner = if (wasInBg) {
                "$targetName brought back to split-screen"
            } else {
                "$targetName opened in split-screen"
            }
        }
    }

    val previewView = remember(activity) {
        PreviewView(activity).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    // Bind live CameraX Preview + VideoCapture whenever camera permission or resolution changes
    DisposableEffect(hasCameraPermission, prefs.videoResolution) {
        var boundProvider: ProcessCameraProvider? = null
        if (hasCameraPermission) {
            val cameraProviderFuture = ProcessCameraProvider.getInstance(activity)
            cameraProviderFuture.addListener({
                try {
                    val provider = cameraProviderFuture.get()
                    boundProvider = provider

                    val preview = Preview.Builder().build().apply {
                        surfaceProvider = previewView.surfaceProvider
                    }

                    val targetQuality = if (prefs.videoResolution == "4K") Quality.UHD else Quality.FHD
                    val qualitySelector = QualitySelector.fromOrderedList(
                        listOf(targetQuality, Quality.FHD, Quality.HD),
                        FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                    )
                    val recorder = Recorder.Builder()
                        .setQualitySelector(qualitySelector)
                        .build()
                    val videoCapture = VideoCapture.withOutput(recorder)

                    provider.unbindAll()
                    provider.bindToLifecycle(
                        activity,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        videoCapture
                    )

                    activeVideoCapture = videoCapture
                    cameraErrorText = null
                } catch (e: Exception) {
                    Log.e("MainRecordingScreen", "CameraX bind failed", e)
                    cameraErrorText = "Camera unavailable: ${e.localizedMessage ?: "hardware error"}"
                }
            }, ContextCompat.getMainExecutor(activity))
        } else {
            activeVideoCapture = null
        }

        onDispose {
            try {
                boundProvider?.unbindAll()
            } catch (_: Exception) {
            }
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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(RydeCamBlack)
    ) {
        val isLandscape = maxWidth > maxHeight
        val isCompactHud = isNavSplitVisible || isInSplitScreen

        val dashcamModifier = when {
            !isNavSplitVisible -> Modifier.fillMaxSize()
            isLandscape -> Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.55f)
                .align(Alignment.CenterEnd)
            else -> Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.56f)
                .align(Alignment.BottomCenter)
        }

        val navPaneModifier = when {
            !isNavSplitVisible -> Modifier.size(0.dp)
            isLandscape -> Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.45f)
                .align(Alignment.CenterStart)
            else -> Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.44f)
                .align(Alignment.TopCenter)
        }

        // 1. PERSISTENT SPLIT-SCREEN NAVIGATION PANE (Only active split app visible; other launched apps stay alive in background)
        if (launchedNavPackages.isNotEmpty()) {
            Column(
                modifier = navPaneModifier
                    .background(Color(0xFF0A0F1A))
                    .then(
                        if (isNavSplitVisible) {
                            Modifier.border(1.dp, HudCyan.copy(alpha = 0.35f))
                        } else Modifier
                    )
            ) {
                if (activeSplitNavPackage != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF070B12))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Navigation,
                                contentDescription = null,
                                tint = SpeedometerGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = navManager.getAppDisplayName(activeSplitNavPackage),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(HudCyan.copy(alpha = 0.16f))
                                    .border(1.dp, HudCyan.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                    .clickable { onOpenNavigationCompanion() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = "Select Companion Navigation App",
                                    tint = HudCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "APPS",
                                    color = HudCyan,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = {
                                    onActivateSplitNav(activeSplitNavPackage)
                                    onSetExternalNavLaunching()
                                    navManager.openOrBringToSplitScreen(activeSplitNavPackage)
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.OpenInNew,
                                    contentDescription = "Open Standalone App",
                                    tint = TextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(
                                onClick = { handleNavToggle() },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VisibilityOff,
                                    contentDescription = "Exit Split Screen",
                                    tint = AccentAmber,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = if (isNavSplitVisible) {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    } else {
                        Modifier.size(0.dp)
                    }
                ) {
                    launchedNavPackages.forEach { pkg ->
                        val isThisActive = pkg == activeSplitNavPackage
                        key(pkg) {
                            AndroidView(
                                factory = {
                                    val wv = getOrCreateWebView(pkg)
                                    (wv.parent as? ViewGroup)?.removeView(wv)
                                    wv
                                },
                                update = { view ->
                                    view.visibility = if (isThisActive) View.VISIBLE else View.GONE
                                },
                                modifier = if (isThisActive) {
                                    Modifier.fillMaxSize()
                                } else {
                                    Modifier.size(0.dp)
                                }
                            )
                        }
                    }
                }
            }
        }

        // 2. PRIMARY RYDECAM DASHCAM VIEW & HUD (Full screen when split exited; 55-56% in split-screen)
        Box(modifier = dashcamModifier.background(RydeCamBlack)) {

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
                            modifier = Modifier.size(if (isCompactHud) 30.dp else 40.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "CAMERA & GPS PERMISSION REQUIRED",
                            color = Color.White,
                            fontSize = if (isCompactHud) 12.sp else 14.sp,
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
                    .padding(
                        horizontal = if (isCompactHud) 12.dp else 16.dp,
                        vertical = if (isCompactHud) 8.dp else 12.dp
                    )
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
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(HudCyan.copy(alpha = 0.16f))
                                .border(1.dp, HudCyan.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                .clickable { onOpenNavigationCompanion() }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Nav Apps",
                                tint = HudCyan,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "NAV APPS",
                                color = HudCyan,
                                fontSize = 10.sp,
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

            // NAV TOGGLE STATUS BANNER
            if (navStatusBanner != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = if (isCompactHud) 68.dp else 86.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.86f))
                        .border(1.dp, HudCyan.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = navStatusBanner ?: "",
                        color = HudCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // SPEEDOMETER HUD CENTER
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = if (isCompactHud) 24.dp else 40.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = telemetry.getDisplaySpeed(prefs.speedUnit),
                            color = SpeedometerGreen,
                            fontSize = if (isCompactHud) 52.sp else 82.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = (-2).sp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = telemetry.getDisplaySpeedUnit(prefs.speedUnit),
                            color = SpeedometerGreen.copy(alpha = 0.8f),
                            fontSize = if (isCompactHud) 15.sp else 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = if (isCompactHud) 10.dp else 16.dp)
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
                            fontSize = if (isCompactHud) 11.sp else 13.sp,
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
                            fontSize = if (isCompactHud) 11.sp else 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = String.format("G-FORCE: %.2f G", gForce),
                            color = if (gForce > 2.0f) AccentAmber else TextMuted,
                            fontSize = if (isCompactHud) 11.sp else 12.sp,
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
                    .padding(
                        horizontal = if (isCompactHud) 10.dp else 16.dp,
                        vertical = if (isCompactHud) 10.dp else 20.dp
                    )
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
                        isActive = isNavSplitVisible,
                        hasBackgroundSession = launchedNavPackages.isNotEmpty() && !isNavSplitVisible,
                        isCompact = isCompactHud,
                        onClick = { handleNavToggle() },
                        onLongClick = onOpenNavigationCompanion
                    )

                    DockIconButton(
                        icon = Icons.Default.Security,
                        label = "LOCK",
                        tint = AccentAmber,
                        isProminent = true,
                        isCompact = isCompactHud,
                        onClick = {
                            service?.incidentDetector?.triggerManualLock()
                        }
                    )

                    Box(
                        modifier = Modifier
                            .size(if (isCompactHud) 56.dp else 72.dp)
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
                            modifier = Modifier.size(if (isCompactHud) 28.dp else 36.dp)
                        )
                    }

                    DockIconButton(
                        icon = Icons.Default.Folder,
                        label = "CLIPS",
                        tint = Color.White,
                        isCompact = isCompactHud,
                        onClick = onOpenLibrary
                    )

                    DockIconButton(
                        icon = Icons.Default.Settings,
                        label = "SETUP",
                        tint = TextMuted,
                        isCompact = isCompactHud,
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
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DockIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    isProminent: Boolean = false,
    isActive: Boolean = false,
    hasBackgroundSession: Boolean = false,
    isCompact: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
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
        modifier = Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick
        )
    ) {
        Box(
            modifier = Modifier
                .size(if (isCompact) 42.dp else 48.dp)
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
                modifier = Modifier.size(if (isCompact) 20.dp else 24.dp)
            )
            if (isActive || hasBackgroundSession) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (isActive) SpeedometerGreen else AccentAmber)
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = tint,
            fontSize = if (isCompact) 9.sp else 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
