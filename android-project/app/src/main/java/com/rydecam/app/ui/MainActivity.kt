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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.rydecam.app.RydeCamApplication
import com.rydecam.app.i18n.LocaleHelper
import com.rydecam.app.recording.DashcamRecordingService
import com.rydecam.app.storage.StorageAllocationCheck
import com.rydecam.app.ui.dialogs.PaywallDialog
import com.rydecam.app.ui.dialogs.StorageWarningDialog
import com.rydecam.app.ui.screens.AboutScreen
import com.rydecam.app.ui.screens.LibraryScreen
import com.rydecam.app.ui.screens.MainRecordingScreen
import com.rydecam.app.ui.screens.SettingsScreen
import com.rydecam.app.ui.theme.RydeCamTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var recordingService by mutableStateOf<DashcamRecordingService?>(null)
    private var hasCameraPermission by mutableStateOf(false)
    private var hasLocationPermission by mutableStateOf(false)
    private var isBound = false
    private var appliedLocaleTag: String = LocaleHelper.DEFAULT_LOCALE_TAG
    private var storageWarning by mutableStateOf<StorageAllocationCheck?>(null)
    private var hasCompletedLaunchStorageCheck = false

    companion object {
        private const val KEY_STORAGE_CHECK_DONE = "storage_check_done"
    }

    override fun attachBaseContext(newBase: Context) {
        val wrapped = LocaleHelper.wrapContext(newBase)
        appliedLocaleTag = LocaleHelper.detectSupportedLocaleTag(newBase)
        super.attachBaseContext(wrapped)
    }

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
        RydeCamApplication.instance.dayNightModeController.refreshPermissionAndCachedLocation()
        if (hasLocationPermission) {
            recordingService?.gpsSpeedProvider?.startTracking()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        refreshPermissionStates()
        requestRequiredPermissions()

        val intent = Intent(this, DashcamRecordingService::class.java)
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)

        lifecycleScope.launch {
            RydeCamApplication.instance.billingRepository.resolvedPricing.collect { pricing ->
                val playCountry = pricing.playCountryCode ?: return@collect
                LocaleHelper.cacheCountryCode(this@MainActivity, playCountry)
                if (!LocaleHelper.hasExplicitPerAppLocale(this@MainActivity)) {
                    val detectedTag = LocaleHelper.detectSupportedLocaleTag(this@MainActivity, playCountry)
                    if (detectedTag != appliedLocaleTag) {
                        appliedLocaleTag = detectedTag
                        recreate()
                    }
                }
            }
        }

        hasCompletedLaunchStorageCheck = savedInstanceState?.getBoolean(KEY_STORAGE_CHECK_DONE, false) ?: false
        if (!hasCompletedLaunchStorageCheck) {
            hasCompletedLaunchStorageCheck = true
            lifecycleScope.launch {
                val result = RydeCamApplication.instance.storageQuotaManager.checkQuotaAllocation()
                if (!result.canAllocate) {
                    storageWarning = result
                }
            }
        }

        setContent {
            val dayNightState by RydeCamApplication.instance.dayNightModeController.state.collectAsState()
            RydeCamTheme(isNightMode = dayNightState.isNightMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation(
                        activity = this,
                        recordingService = recordingService,
                        hasCameraPermission = hasCameraPermission,
                        storageWarning = storageWarning,
                        onDismissStorageWarning = { storageWarning = null },
                        onRequestPermissions = { requestRequiredPermissions() }
                    )
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_STORAGE_CHECK_DONE, hasCompletedLaunchStorageCheck)
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStates()
        RydeCamApplication.instance.dayNightModeController.refreshPermissionAndCachedLocation()
        if (hasLocationPermission) {
            recordingService?.gpsSpeedProvider?.startTracking()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val isRecActive = recordingService?.segmentedRecorder?.isRecording?.value == true
        val shouldEnterPip = isRecActive &&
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
    LIBRARY,
    ABOUT
}

@Composable
fun AppNavigation(
    activity: MainActivity,
    recordingService: DashcamRecordingService?,
    hasCameraPermission: Boolean,
    storageWarning: StorageAllocationCheck?,
    onDismissStorageWarning: () -> Unit,
    onRequestPermissions: () -> Unit
) {
    var currentScreen by remember { mutableStateOf(Screen.MAIN) }
    var showPaywall by remember { mutableStateOf(false) }

    BackHandler(enabled = currentScreen != Screen.MAIN) {
        currentScreen = if (currentScreen == Screen.ABOUT) Screen.SETTINGS else Screen.MAIN
    }

    Box(modifier = Modifier.fillMaxSize()) {
        MainRecordingScreen(
            activity = activity,
            service = recordingService,
            hasCameraPermission = hasCameraPermission,
            onRequestPermissions = onRequestPermissions,
            onOpenSettings = { currentScreen = Screen.SETTINGS },
            onOpenLibrary = { currentScreen = Screen.LIBRARY }
        )

        when (currentScreen) {
            Screen.MAIN -> Unit
            Screen.SETTINGS -> SettingsScreen(
                onNavigateBack = { currentScreen = Screen.MAIN },
                onTriggerPaywall = { showPaywall = true },
                onRequestLocationPermission = onRequestPermissions,
                onOpenAbout = { currentScreen = Screen.ABOUT }
            )
            Screen.LIBRARY -> LibraryScreen(
                onNavigateBack = { currentScreen = Screen.MAIN }
            )
            Screen.ABOUT -> AboutScreen(
                onNavigateBack = { currentScreen = Screen.SETTINGS },
                onCloseAll = { currentScreen = Screen.MAIN }
            )
        }
    }

    if (showPaywall) {
        PaywallDialog(
            activity = activity,
            onDismiss = { showPaywall = false }
        )
    }

    if (storageWarning != null) {
        StorageWarningDialog(
            checkResult = storageWarning,
            onDismiss = onDismissStorageWarning,
            onOpenSettings = { currentScreen = Screen.SETTINGS }
        )
    }
}
