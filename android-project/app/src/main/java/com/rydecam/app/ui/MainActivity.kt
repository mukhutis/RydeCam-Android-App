package com.rydecam.app.ui

import android.Manifest
import android.app.PictureInPictureParams
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.rydecam.app.recording.DashcamRecordingService
import com.rydecam.app.ui.dialogs.PaywallDialog
import com.rydecam.app.ui.dialogs.SplitScreenGuideDialog
import com.rydecam.app.ui.screens.LibraryScreen
import com.rydecam.app.ui.screens.MainRecordingScreen
import com.rydecam.app.ui.screens.SettingsScreen
import com.rydecam.app.ui.theme.RydeCamTheme

class MainActivity : ComponentActivity() {

    private var recordingService by mutableStateOf<DashcamRecordingService?>(null)
    private var hasCameraPermission by mutableStateOf(false)
    private var hasLocationPermission by mutableStateOf(false)
    private var isInSplitScreen by mutableStateOf(false)
    private var launchedNavPackages by mutableStateOf(setOf<String>())
    private var activeSplitNavPackage by mutableStateOf<String?>(null)
    private var isLaunchingCompanionNav = false
    private var isBound = false

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as DashcamRecordingService.LocalBinder
            val boundService = binder.getService()
            recordingService = boundService
            isBound = true
            if (hasLocationPermission) {
                boundService.gpsSpeedProvider.startTracking()
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            recordingService = null
            isBound = false
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        refreshPermissionStates()
        if (hasLocationPermission) {
            recordingService?.gpsSpeedProvider?.startTracking()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        refreshPermissionStates()
        isInSplitScreen = isInMultiWindowMode
        requestRequiredPermissions()

        val intent = Intent(this, DashcamRecordingService::class.java)
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)

        setContent {
            RydeCamTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation(
                        activity = this,
                        recordingService = recordingService,
                        hasCameraPermission = hasCameraPermission,
                        isInSplitScreen = isInSplitScreen,
                        launchedNavPackages = launchedNavPackages,
                        activeSplitNavPackage = activeSplitNavPackage,
                        onSetExternalNavLaunching = { isLaunchingCompanionNav = true },
                        onActivateSplitNav = { pkg ->
                            launchedNavPackages = launchedNavPackages + pkg
                            activeSplitNavPackage = pkg
                        },
                        onExitSplitNav = {
                            activeSplitNavPackage = null
                        },
                        onRequestPermissions = { requestRequiredPermissions() }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStates()
        isInSplitScreen = isInMultiWindowMode
        isLaunchingCompanionNav = false
        if (hasLocationPermission) {
            recordingService?.gpsSpeedProvider?.startTracking()
        }
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        isInSplitScreen = isInMultiWindowMode
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val isRecActive = recordingService?.segmentedRecorder?.isRecording?.value == true
        val shouldEnterPip = (isLaunchingCompanionNav || isRecActive) &&
            !isInMultiWindowMode &&
            hasCameraPermission &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

        if (shouldEnterPip) {
            try {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            } catch (_: Exception) {
            }
        }
        isLaunchingCompanionNav = false
    }

    private fun refreshPermissionStates() {
        hasCameraPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        val fine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        hasLocationPermission = fine || coarse
    }

    private fun requestRequiredPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isBound) {
            unbindService(serviceConnection)
            isBound = false
        }
    }
}

enum class Screen {
    MAIN,
    SETTINGS,
    LIBRARY
}

@Composable
fun AppNavigation(
    activity: MainActivity,
    recordingService: DashcamRecordingService?,
    hasCameraPermission: Boolean,
    isInSplitScreen: Boolean,
    launchedNavPackages: Set<String>,
    activeSplitNavPackage: String?,
    onSetExternalNavLaunching: () -> Unit,
    onActivateSplitNav: (String) -> Unit,
    onExitSplitNav: () -> Unit,
    onRequestPermissions: () -> Unit
) {
    var currentScreen by remember { mutableStateOf(Screen.MAIN) }
    var showPaywall by remember { mutableStateOf(false) }
    var showSplitScreenGuide by remember { mutableStateOf(false) }

    BackHandler(enabled = currentScreen != Screen.MAIN || activeSplitNavPackage != null) {
        if (currentScreen != Screen.MAIN) {
            currentScreen = Screen.MAIN
        } else if (activeSplitNavPackage != null) {
            onExitSplitNav()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        MainRecordingScreen(
            activity = activity,
            service = recordingService,
            hasCameraPermission = hasCameraPermission,
            isInSplitScreen = isInSplitScreen,
            launchedNavPackages = launchedNavPackages,
            activeSplitNavPackage = activeSplitNavPackage,
            onSetExternalNavLaunching = onSetExternalNavLaunching,
            onActivateSplitNav = onActivateSplitNav,
            onExitSplitNav = onExitSplitNav,
            onRequestPermissions = onRequestPermissions,
            onOpenSettings = { currentScreen = Screen.SETTINGS },
            onOpenLibrary = { currentScreen = Screen.LIBRARY },
            onOpenNavigationCompanion = { showSplitScreenGuide = true }
        )

        when (currentScreen) {
            Screen.MAIN -> Unit
            Screen.SETTINGS -> SettingsScreen(
                onNavigateBack = { currentScreen = Screen.MAIN },
                onTriggerPaywall = { showPaywall = true }
            )
            Screen.LIBRARY -> LibraryScreen(
                onNavigateBack = { currentScreen = Screen.MAIN }
            )
        }
    }

    if (showPaywall) {
        PaywallDialog(
            activity = activity,
            onDismiss = { showPaywall = false }
        )
    }

    if (showSplitScreenGuide) {
        SplitScreenGuideDialog(
            context = activity,
            launchedNavPackages = launchedNavPackages,
            activeSplitNavPackage = activeSplitNavPackage,
            onActivateSplitNav = onActivateSplitNav,
            onExitSplitNav = onExitSplitNav,
            onExternalNavLaunched = {
                onSetExternalNavLaunching()
            },
            onDismiss = { showSplitScreenGuide = false }
        )
    }
}
