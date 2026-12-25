package com.rydecam.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.rydecam.app.billing.BillingRepository
import com.rydecam.app.database.DashcamDatabase
import com.rydecam.app.recording.GpsTrackRecorder
import com.rydecam.app.recording.VideoGpsBurnInProcessor
import com.rydecam.app.settings.UserPreferencesRepository
import com.rydecam.app.storage.StorageQuotaManager
import com.rydecam.app.theme.DayNightModeController

class RydeCamApplication : Application() {

    lateinit var database: DashcamDatabase
        private set

    lateinit var preferencesRepository: UserPreferencesRepository
        private set

    lateinit var storageQuotaManager: StorageQuotaManager
        private set

    lateinit var billingRepository: BillingRepository
        private set

    val gpsTrackRecorder: GpsTrackRecorder = GpsTrackRecorder()

    lateinit var videoGpsBurnInProcessor: VideoGpsBurnInProcessor
        private set

    lateinit var dayNightModeController: DayNightModeController
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        // Initialize Room Database
        database = DashcamDatabase.getInstance(this)

        // Initialize Preferences Repository (DataStore)
        preferencesRepository = UserPreferencesRepository(this)

        // Initialize Storage Quota & FIFO Manager
        storageQuotaManager = StorageQuotaManager(
            context = this,
            recordingDao = database.recordingDao(),
            incidentDao = database.incidentDao(),
            preferencesRepository = preferencesRepository
        )

        // Initialize frame-synchronized GPS video burn-in pipeline
        videoGpsBurnInProcessor = VideoGpsBurnInProcessor(
            context = this,
            recordingDao = database.recordingDao(),
            storageQuotaManager = storageQuotaManager
        )

        // Initialize Google Play Billing Repository
        billingRepository = BillingRepository(this)
        billingRepository.startConnection()

        // Initialize sunrise/sunset-driven Day/Night mode controller (zero sensors, passive location)
        dayNightModeController = DayNightModeController(
            context = this,
            preferencesRepository = preferencesRepository
        )
        dayNightModeController.start()

        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                RECORDING_NOTIFICATION_CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }

            val incidentChannel = NotificationChannel(
                INCIDENT_NOTIFICATION_CHANNEL_ID,
                getString(R.string.incident_notification_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.incident_notification_channel_desc)
                enableVibration(true)
            }

            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
            notificationManager.createNotificationChannel(incidentChannel)
        }
    }

    companion object {
        const val RECORDING_NOTIFICATION_CHANNEL_ID = "rydecam_foreground_recording"
        const val INCIDENT_NOTIFICATION_CHANNEL_ID = "rydecam_incident_detected"

        lateinit var instance: RydeCamApplication
            private set
    }
}
