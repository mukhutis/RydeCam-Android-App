package com.rydecam.app.recording

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.rydecam.app.R
import com.rydecam.app.RydeCamApplication
import com.rydecam.app.camera.VideoResolution
import com.rydecam.app.config.RydeCamConfig
import com.rydecam.app.i18n.LocaleHelper
import com.rydecam.app.incident.GSensorIncidentDetector
import com.rydecam.app.location.GpsSpeedProvider
import com.rydecam.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class DashcamRecordingService : Service() {

    private val tag = "RydeCamService"
    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())

    private var wakeLock: PowerManager.WakeLock? = null
    lateinit var segmentedRecorder: SegmentedRecorder
        private set
    lateinit var incidentDetector: GSensorIncidentDetector
        private set
    lateinit var gpsSpeedProvider: GpsSpeedProvider
        private set
    lateinit var rollingIncidentBuffer: RollingIncidentBuffer
        private set

    @Volatile
    private var gpsOverlayEnabled: Boolean = true

    @Volatile
    private var speedUnit: String = "KMH"

    inner class LocalBinder : Binder() {
        fun getService(): DashcamRecordingService = this@DashcamRecordingService
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        val app = application as RydeCamApplication

        rollingIncidentBuffer = RollingIncidentBuffer(
            recordingDao = app.database.recordingDao(),
            incidentDao = app.database.incidentDao(),
            storageQuotaManager = app.storageQuotaManager,
            activeRecordingPathProvider = {
                if (::segmentedRecorder.isInitialized) segmentedRecorder.getCurrentSegmentFilePath() else null
            }
        )

        segmentedRecorder = SegmentedRecorder(
            context = this,
            recordingDao = app.database.recordingDao(),
            storageQuotaManager = app.storageQuotaManager,
            rollingIncidentBuffer = rollingIncidentBuffer,
            gpsTrackRecorder = app.gpsTrackRecorder,
            videoGpsBurnInProcessor = app.videoGpsBurnInProcessor,
            gpsOverlayEnabledProvider = { gpsOverlayEnabled }
        )

        incidentDetector = GSensorIncidentDetector(
            context = this,
            preferencesRepository = app.preferencesRepository
        )

        gpsSpeedProvider = GpsSpeedProvider(context = this)

        acquireWakeLock()
        incidentDetector.startMonitoring()
        if (gpsSpeedProvider.hasLocationPermission()) {
            gpsSpeedProvider.startTracking()
        }

        serviceScope.launch {
            incidentDetector.incidentEvents.collectLatest { incidentEvent ->
                Log.w(tag, "Incident event received by Service! Peak G: ${incidentEvent.peakGForce}")
                val currentTelemetry = gpsSpeedProvider.telemetry.value
                val enrichedEvent = incidentEvent.copy(
                    speedKmh = currentTelemetry.speedKmh,
                    latitude = currentTelemetry.latitude,
                    longitude = currentTelemetry.longitude
                )
                rollingIncidentBuffer.handleIncidentTrigger(enrichedEvent)
            }
        }

        serviceScope.launch {
            app.preferencesRepository.userPreferencesFlow.collectLatest { prefs ->
                gpsOverlayEnabled = prefs.gpsOverlayEnabled
                speedUnit = prefs.speedUnit
            }
        }

        serviceScope.launch {
            gpsSpeedProvider.telemetry.collectLatest { telemetry ->
                segmentedRecorder.updateTelemetry(telemetry)
                app.gpsTrackRecorder.recordSample(telemetry)
                app.billingRepository.updateGpsLocation(telemetry.latitude, telemetry.longitude)
                app.dayNightModeController.updateLocation(telemetry.latitude, telemetry.longitude)
            }
        }

        serviceScope.launch {
            while (isActive) {
                delay(1000)
                if (segmentedRecorder.isRecording.value) {
                    updateForegroundNotification()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_RECORDING -> {
                val is4k = intent.getBooleanExtra(EXTRA_IS_4K, false)
                val audio = intent.getBooleanExtra(EXTRA_AUDIO_ENABLED, false)

                if (gpsSpeedProvider.hasLocationPermission()) {
                    gpsSpeedProvider.startTracking()
                }

                startForegroundNotification()

                serviceScope.launch {
                    val started = segmentedRecorder.startRecording(
                        segmentMinutes = RydeCamConfig.SEGMENT_LENGTH_MINUTES,
                        resolution = if (is4k) VideoResolution.UHD_4K else VideoResolution.FHD_1080P,
                        audioEnabled = audio
                    )
                    if (!started) {
                        Log.w(tag, "Recording could not start; stopping foreground state.")
                        stopForeground(STOP_FOREGROUND_REMOVE)
                    }
                }
            }
            ACTION_STOP_RECORDING -> {
                serviceScope.launch {
                    segmentedRecorder.stopRecording()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
            ACTION_TRIGGER_LOCK -> {
                incidentDetector.triggerManualLock()
            }
        }
        return START_STICKY
    }

    private fun acquireWakeLock() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "RydeCam:ForegroundRecordingWakeLock"
        ).apply {
            setReferenceCounted(false)
            acquire(12 * 60 * 60 * 1000L)
        }
        Log.d(tag, "Partial WakeLock acquired.")
    }

    private fun startForegroundNotification() {
        val notification = buildNotification(
            getString(R.string.service_notification_active_title),
            getString(R.string.service_notification_active_content)
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val hasCamera = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            val hasLocation = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

            var serviceTypes = 0
            if (hasCamera) {
                serviceTypes = serviceTypes or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
            if (hasLocation) {
                serviceTypes = serviceTypes or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            }

            try {
                if (serviceTypes != 0) {
                    startForeground(NOTIFICATION_ID, notification, serviceTypes)
                } else {
                    Log.w(tag, "No camera or location permission granted for foreground service.")
                }
            } catch (e: SecurityException) {
                Log.e(tag, "Foreground service permission denied by OS", e)
            }
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateForegroundNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val canNotify = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!canNotify) return
        }
        val elapsed = segmentedRecorder.totalRecordingDurationSec.value
        val minutes = elapsed / 60
        val seconds = elapsed % 60
        val unit = speedUnit
        val isMph = unit.equals("MPH", ignoreCase = true) || unit.equals("M/HR", ignoreCase = true)
        val speedStr = gpsSpeedProvider.telemetry.value.getDisplaySpeed(unit)
        val unitLabel = getString(if (isMph) R.string.unit_mph else R.string.unit_kmh)
        val content = getString(R.string.service_notification_rec_content, minutes, seconds, speedStr, unitLabel)

        val notification = buildNotification(getString(R.string.service_notification_title), content)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            Log.w(tag, "Notification update skipped", e)
        }
    }

    private fun buildNotification(title: String, content: String): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, DashcamRecordingService::class.java).apply {
            action = ACTION_STOP_RECORDING
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val lockIntent = Intent(this, DashcamRecordingService::class.java).apply {
            action = ACTION_TRIGGER_LOCK
        }
        val lockPendingIntent = PendingIntent.getService(
            this,
            2,
            lockIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, RydeCamApplication.RECORDING_NOTIFICATION_CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(content)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .addAction(android.R.drawable.ic_menu_save, getString(R.string.service_action_lock_event), lockPendingIntent)
            .addAction(android.R.drawable.ic_media_pause, getString(R.string.service_action_stop), stopPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        incidentDetector.stopMonitoring()
        gpsSpeedProvider.stopTracking()
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
                Log.d(tag, "WakeLock released.")
            }
        } catch (e: Exception) {
            Log.e(tag, "Error releasing WakeLock", e)
        }
    }

    companion object {
        const val NOTIFICATION_ID = 1001
        const val ACTION_START_RECORDING = "com.rydecam.action.START_RECORDING"
        const val ACTION_STOP_RECORDING = "com.rydecam.action.STOP_RECORDING"
        const val ACTION_TRIGGER_LOCK = "com.rydecam.action.TRIGGER_LOCK"

        const val EXTRA_IS_4K = "extra_is_4k"
        const val EXTRA_AUDIO_ENABLED = "extra_audio_enabled"
    }
}
