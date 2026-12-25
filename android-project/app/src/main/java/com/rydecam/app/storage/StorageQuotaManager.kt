package com.rydecam.app.storage

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.util.Log
import androidx.core.content.FileProvider
import com.rydecam.app.database.IncidentDao
import com.rydecam.app.database.RecordingDao
import com.rydecam.app.database.RecordingEntity
import com.rydecam.app.settings.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class StorageQuotaManager(
    private val context: Context,
    private val recordingDao: RecordingDao,
    private val incidentDao: IncidentDao,
    private val preferencesRepository: UserPreferencesRepository,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {
    private val mutex = Mutex()
    private val tag = "RydeCamStorageQuota"

    @Volatile
    private var activeRecordingPath: String? = null

    @Volatile
    private var burnInActivePaths: Set<String> = emptySet()

    val safetyMarginBytes: Long = 500L * 1024L * 1024L // 500 MB

    private val bytesPerSecond1080p: Long = 2_500_000L
    private val bytesPerSecond4K: Long = 6_000_000L

    private val _storageStats = MutableStateFlow(
        StorageStats(
            quotaBytes = 16L * 1024L * 1024L * 1024L,
            usedBytes = 0L,
            protectedBytes = 0L,
            unprotectedBytes = 0L,
            freeDeviceBytes = 0L,
            safetyMarginBytes = safetyMarginBytes,
            estimatedRemainingSeconds = 0L,
            isQuotaExhausted = false,
            isProtectedOverflow = false
        )
    )
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    private val _storageAlerts = MutableSharedFlow<StorageAlert>()
    val storageAlerts: SharedFlow<StorageAlert> = _storageAlerts.asSharedFlow()

    init {
        scope.launch {
            ensureStorageDirectories()
            reconcileStorage()
            refreshStats()
        }
    }

    fun setActiveRecordingPath(path: String?) {
        activeRecordingPath = path
    }

    fun setBurnInActive(path: String, active: Boolean) {
        burnInActivePaths = if (active) burnInActivePaths + path else burnInActivePaths - path
    }

    private fun isPathBusy(path: String?): Boolean {
        if (path == null) return false
        return path == activeRecordingPath || path in burnInActivePaths
    }

    suspend fun getSelectedQuotaBytes(): Long {
        val prefs = preferencesRepository.userPreferencesFlow.first()
        return prefs.storageQuotaGb.toLong() * 1024L * 1024L * 1024L
    }

    private fun computeEffectiveQuotaBytes(
        selectedQuotaBytes: Long,
        usedBytes: Long,
        freeDeviceBytes: Long
    ): Long {
        if (freeDeviceBytes == Long.MAX_VALUE) return selectedQuotaBytes
        val allocatableBytes = (usedBytes + freeDeviceBytes).coerceAtLeast(0L)
        return minOf(selectedQuotaBytes, allocatableBytes)
    }

    suspend fun refreshStats(): StorageStats = mutex.withLock {
        val selectedQuotaBytes = getSelectedQuotaBytes()
        val totalUsedBytes = recordingDao.getTotalStorageUsedBytes()
        val allRecordings = recordingDao.getAllRecordingsList()
        val protectedBytes = allRecordings.filter { it.isProtected }.sumOf { it.fileSizeBytes }
        val unprotectedBytes = totalUsedBytes - protectedBytes

        val freeDeviceBytes = getAvailableStorageBytes()
        val effectiveQuotaBytes = computeEffectiveQuotaBytes(selectedQuotaBytes, totalUsedBytes, freeDeviceBytes)
        val isCappedByDeviceStorage = effectiveQuotaBytes < selectedQuotaBytes
        val currentBitrate = getCurrentEstimatedBytesPerSecond()

        val availableQuotaBytes = (effectiveQuotaBytes - totalUsedBytes - safetyMarginBytes).coerceAtLeast(0L)
        val effectiveAvailableBytes = if (freeDeviceBytes == Long.MAX_VALUE) {
            availableQuotaBytes
        } else {
            minOf(availableQuotaBytes, (freeDeviceBytes - safetyMarginBytes).coerceAtLeast(0L))
        }
        val estimatedRemainingSec = if (currentBitrate > 0) effectiveAvailableBytes / currentBitrate else 0L

        val isProtectedOverflow = (protectedBytes + safetyMarginBytes) >= effectiveQuotaBytes
        val isQuotaExhausted = (totalUsedBytes + safetyMarginBytes) >= effectiveQuotaBytes && unprotectedBytes == 0L

        val stats = StorageStats(
            quotaBytes = selectedQuotaBytes,
            usedBytes = totalUsedBytes,
            protectedBytes = protectedBytes,
            unprotectedBytes = unprotectedBytes,
            freeDeviceBytes = freeDeviceBytes,
            safetyMarginBytes = safetyMarginBytes,
            estimatedRemainingSeconds = estimatedRemainingSec,
            isQuotaExhausted = isQuotaExhausted,
            isProtectedOverflow = isProtectedOverflow,
            effectiveQuotaBytes = effectiveQuotaBytes,
            isCappedByDeviceStorage = isCappedByDeviceStorage
        )
        _storageStats.value = stats
        return@withLock stats
    }

    /**
     * Checks whether the device has enough available space (including footage
     * RydeCam has already recorded inside the quota) to accommodate the full
     * selected recording quota plus the mandatory safety margin.
     */
    suspend fun checkQuotaAllocation(): StorageAllocationCheck {
        val stats = refreshStats()
        val quotaGb = (stats.quotaBytes / (1024L * 1024L * 1024L)).toInt()
        if (stats.freeDeviceBytes == Long.MAX_VALUE) {
            return StorageAllocationCheck(
                canAllocate = true,
                quotaGb = quotaGb,
                quotaBytes = stats.quotaBytes,
                usedByAppBytes = stats.usedBytes,
                freeDeviceBytes = stats.freeDeviceBytes,
                safetyMarginBytes = stats.safetyMarginBytes,
                shortfallBytes = 0L
            )
        }
        val requiredBytes = stats.quotaBytes + stats.safetyMarginBytes
        val allocatableBytes = stats.usedBytes + stats.freeDeviceBytes
        val shortfallBytes = (requiredBytes - allocatableBytes).coerceAtLeast(0L)
        return StorageAllocationCheck(
            canAllocate = shortfallBytes == 0L,
            quotaGb = quotaGb,
            quotaBytes = stats.quotaBytes,
            usedByAppBytes = stats.usedBytes,
            freeDeviceBytes = stats.freeDeviceBytes,
            safetyMarginBytes = stats.safetyMarginBytes,
            shortfallBytes = shortfallBytes
        )
    }

    suspend fun ensureSpaceForNextSegment(estimatedSegmentBytes: Long = 300L * 1024L * 1024L): Boolean = mutex.withLock {
        ensureStorageDirectories()
        val selectedQuotaBytes = getSelectedQuotaBytes()
        var currentTotalBytes = recordingDao.getTotalStorageUsedBytes()
        var deviceFreeBytes = getAvailableStorageBytes()
        var effectiveQuotaBytes = computeEffectiveQuotaBytes(selectedQuotaBytes, currentTotalBytes, deviceFreeBytes)
        val requiredHeadroom = estimatedSegmentBytes + safetyMarginBytes

        if (effectiveQuotaBytes < selectedQuotaBytes) {
            Log.w(
                tag,
                "Selected quota (${selectedQuotaBytes / (1024 * 1024)} MB) exceeds available space. " +
                    "Working strictly within effective quota (${effectiveQuotaBytes / (1024 * 1024)} MB)."
            )
        }

        while ((currentTotalBytes + requiredHeadroom) > effectiveQuotaBytes) {
            val candidates = recordingDao.getOldestUnprotectedRecordings(limit = 1)
            if (candidates.isEmpty()) {
                if (deviceFreeBytes != Long.MAX_VALUE && deviceFreeBytes < requiredHeadroom) {
                    Log.w(tag, "Available storage (${deviceFreeBytes / (1024 * 1024)} MB) is below required headroom. Blocking further writes.")
                    _storageAlerts.emit(StorageAlert.LowDeviceStorage(deviceFreeBytes / (1024 * 1024)))
                } else {
                    Log.w(tag, "Effective storage quota reached and all remaining recordings are PROTECTED incidents.")
                    _storageAlerts.emit(
                        StorageAlert.ProtectedStorageFull(
                            "Protected incident clips are occupying the available quota limit. Please review or free space in Library."
                        )
                    )
                }
                return false
            }

            val oldest = candidates.first()
            deleteRecordingFileAndRecord(oldest)
            _storageAlerts.emit(StorageAlert.OldestSegmentPurged)
            currentTotalBytes = recordingDao.getTotalStorageUsedBytes()
            deviceFreeBytes = getAvailableStorageBytes()
            effectiveQuotaBytes = computeEffectiveQuotaBytes(selectedQuotaBytes, currentTotalBytes, deviceFreeBytes)
        }

        // Hard failsafe: never allow writing if real free disk space is below the segment + safety margin.
        val finalFreeBytes = getAvailableStorageBytes()
        if (finalFreeBytes != Long.MAX_VALUE && finalFreeBytes < requiredHeadroom) {
            Log.w(tag, "Final free-space check failed (${finalFreeBytes / (1024 * 1024)} MB free). Blocking write.")
            _storageAlerts.emit(StorageAlert.LowDeviceStorage(finalFreeBytes / (1024 * 1024)))
            return false
        }

        return true
    }

    suspend fun deleteRecordingFileAndRecord(recording: RecordingEntity): Boolean {
        return try {
            val file = File(recording.filePath)
            if (file.exists() && !isPathBusy(file.absolutePath)) {
                file.delete()
            }
            recordingDao.deleteRecording(recording)
            Log.d(tag, "Deleted recording: ${recording.fileName} (${recording.fileSizeBytes / 1024 / 1024} MB)")
            true
        } catch (e: Exception) {
            Log.e(tag, "Failed to delete recording file: ${recording.filePath}", e)
            false
        }
    }

    suspend fun moveRecordingToFolder(
        recording: RecordingEntity,
        toIncidents: Boolean,
        incidentId: Long? = recording.incidentId
    ): RecordingEntity = mutex.withLock {
        return@withLock moveRecordingToFolderInternal(recording, toIncidents, incidentId)
    }

    suspend fun replaceRecordingFileAtomically(
        recordingId: Long,
        burnedTempFile: File
    ): Boolean = mutex.withLock {
        if (!burnedTempFile.exists() || burnedTempFile.length() <= 0L) return@withLock false
        val recording = recordingDao.getRecordingById(recordingId) ?: return@withLock false
        if (activeRecordingPath != null && recording.filePath == activeRecordingPath) {
            return@withLock false
        }

        val currentFile = File(recording.filePath)
        val originalLastModified = if (currentFile.exists()) currentFile.lastModified() else 0L
        val targetParent = currentFile.parentFile ?: return@withLock false
        if (!targetParent.exists()) {
            targetParent.mkdirs()
        }
        ensureNoMediaFile(targetParent)

        val backupFile = File(targetParent, ".bak_${currentFile.name}")
        return@withLock try {
            if (backupFile.exists()) backupFile.delete()
            if (currentFile.exists() && !currentFile.renameTo(backupFile)) {
                Log.w(tag, "Could not back up ${currentFile.absolutePath} before GPS burn-in swap.")
                return@withLock false
            }

            val placed = if (burnedTempFile.renameTo(currentFile)) {
                true
            } else {
                moveFilePreservingMetadata(burnedTempFile, currentFile) != null
            }

            if (!placed) {
                if (backupFile.exists()) backupFile.renameTo(currentFile)
                return@withLock false
            }

            if (originalLastModified > 0L) {
                currentFile.setLastModified(originalLastModified)
            }
            if (backupFile.exists()) backupFile.delete()

            val updatedSize = currentFile.length()
            recordingDao.updateRecording(recording.copy(fileSizeBytes = updatedSize))
            true
        } catch (e: Exception) {
            Log.e(tag, "Atomic swap failed for ${currentFile.absolutePath}", e)
            if (!currentFile.exists() && backupFile.exists()) {
                backupFile.renameTo(currentFile)
            }
            false
        }
    }

    suspend fun moveRecordingProtectionState(
        recording: RecordingEntity,
        protect: Boolean
    ): RecordingEntity {
        val updated = moveRecordingToFolder(
            recording = recording,
            toIncidents = protect,
            incidentId = if (protect) recording.incidentId else null
        )
        refreshStats()
        return updated
    }

    private suspend fun moveRecordingToFolderInternal(
        recording: RecordingEntity,
        toIncidents: Boolean,
        incidentId: Long?
    ): RecordingEntity {
        val updatedFlags = recording.copy(isProtected = toIncidents, incidentId = incidentId)

        if (isPathBusy(recording.filePath)) {
            recordingDao.updateRecording(updatedFlags)
            Log.d(tag, "Deferring move of busy recording file: ${recording.fileName}")
            return updatedFlags
        }

        val sourceFile = File(recording.filePath)
        val targetDir = if (toIncidents) getIncidentRecordingsDirectory() else getRecordingsDirectory()
        val targetFile = File(targetDir, recording.fileName)

        if (!sourceFile.exists()) {
            // If file is already at destination, update DB path cleanly.
            return if (targetFile.exists()) {
                val reconciled = updatedFlags.copy(
                    filePath = targetFile.absolutePath,
                    fileSizeBytes = if (targetFile.length() > 0L) targetFile.length() else recording.fileSizeBytes
                )
                recordingDao.updateRecording(reconciled)
                reconciled
            } else {
                recordingDao.updateRecording(updatedFlags)
                updatedFlags
            }
        }

        val sameFile = try {
            sourceFile.canonicalPath == targetFile.canonicalPath
        } catch (_: Exception) {
            sourceFile.absolutePath == targetFile.absolutePath
        }

        if (sameFile) {
            val synced = updatedFlags.copy(
                fileSizeBytes = if (sourceFile.length() > 0L) sourceFile.length() else recording.fileSizeBytes
            )
            recordingDao.updateRecording(synced)
            return synced
        }

        val movedFile = moveFilePreservingMetadata(sourceFile, targetFile)
        val finalFile = movedFile ?: sourceFile
        val finalSize = if (finalFile.length() > 0L) finalFile.length() else recording.fileSizeBytes

        val updated = updatedFlags.copy(
            filePath = finalFile.absolutePath,
            fileSizeBytes = finalSize
        )
        recordingDao.updateRecording(updated)

        if (movedFile != null) {
            Log.i(
                tag,
                "Moved ${recording.fileName} -> ${if (toIncidents) "$RYDECAM_ROOT_DIR/$INCIDENTS_SUBDIR" else "$RYDECAM_ROOT_DIR/$NORMAL_SUBDIR"}"
            )
        } else {
            Log.w(tag, "Could not move ${recording.fileName}; kept existing path ${sourceFile.absolutePath}")
        }
        return updated
    }

    private fun moveFilePreservingMetadata(sourceFile: File, targetFile: File): File? {
        val originalLastModified = sourceFile.lastModified()
        val parent = targetFile.parentFile ?: return null
        if (!parent.exists()) {
            parent.mkdirs()
        }
        ensureNoMediaFile(parent)

        // If target already has the exact same byte length, remove duplicate source safely.
        if (targetFile.exists() && targetFile.length() == sourceFile.length() && sourceFile.length() > 0L) {
            if (originalLastModified > 0L) {
                targetFile.setLastModified(originalLastModified)
            }
            sourceFile.delete()
            return targetFile
        }

        // Fast path: atomic rename preserving exact contents, filename, and timestamp.
        if (!targetFile.exists() && sourceFile.renameTo(targetFile)) {
            if (originalLastModified > 0L) {
                targetFile.setLastModified(originalLastModified)
            }
            return targetFile
        }

        // Fallback path: copy bit-for-bit to temp file, verify length, rename into place, restore timestamp.
        val tempFile = File(parent, ".tmp_${targetFile.name}")
        return try {
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                    }
                    output.fd.sync()
                }
            }

            if (tempFile.length() != sourceFile.length()) {
                tempFile.delete()
                return null
            }

            if (targetFile.exists()) {
                targetFile.delete()
            }

            if (!tempFile.renameTo(targetFile)) {
                tempFile.delete()
                return null
            }

            if (originalLastModified > 0L) {
                targetFile.setLastModified(originalLastModified)
            }
            sourceFile.delete()
            targetFile
        } catch (e: Exception) {
            tempFile.delete()
            Log.e(tag, "Failed to copy/move ${sourceFile.absolutePath} -> ${targetFile.absolutePath}", e)
            null
        }
    }

    suspend fun reconcileStorage() {
        mutex.withLock<Unit> {
            try {
                ensureStorageDirectories()
                val activePath = activeRecordingPath
                val allRecordings = recordingDao.getAllRecordingsList()

                for (recording in allRecordings) {
                    val file = File(recording.filePath)
                    if (!file.exists()) {
                        if (activePath != null && recording.filePath == activePath) {
                            continue
                        }
                        val targetDir = if (recording.isProtected) {
                            getIncidentRecordingsDirectory()
                        } else {
                            getRecordingsDirectory()
                        }
                        val relocatedFile = File(targetDir, recording.fileName)
                        if (relocatedFile.exists()) {
                            recordingDao.updateRecording(
                                recording.copy(
                                    filePath = relocatedFile.absolutePath,
                                    fileSizeBytes = if (relocatedFile.length() > 0L) relocatedFile.length() else recording.fileSizeBytes
                                )
                            )
                        } else {
                            Log.i(tag, "Reconciling: removing missing file record from DB: ${recording.filePath}")
                            recordingDao.deleteRecording(recording)
                        }
                        continue
                    }

                    val isInCorrectFolder = if (recording.isProtected) {
                        isInDirectory(file, getIncidentRecordingsDirectory())
                    } else {
                        isInDirectory(file, getRecordingsDirectory())
                    }

                    if (!isInCorrectFolder && (activePath == null || recording.filePath != activePath)) {
                        moveRecordingToFolderInternal(recording, recording.isProtected, recording.incidentId)
                    } else if (file.length() != recording.fileSizeBytes && file.length() > 0L) {
                        recordingDao.updateRecording(recording.copy(fileSizeBytes = file.length()))
                    }
                }

                // Migrate any orphaned files still sitting in legacy internal directories.
                migrateOrphanedLegacyFiles(File(context.filesDir, LEGACY_NORMAL_DIR), getRecordingsDirectory(), isProtected = false)
                migrateOrphanedLegacyFiles(File(context.filesDir, LEGACY_INCIDENTS_DIR), getIncidentRecordingsDirectory(), isProtected = true)
            } catch (e: Exception) {
                Log.e(tag, "Storage reconciliation error", e)
            }
        }
    }

    private suspend fun migrateOrphanedLegacyFiles(legacyDir: File, targetDir: File, isProtected: Boolean) {
        if (!legacyDir.exists() || !legacyDir.isDirectory) return
        val files = legacyDir.listFiles { f -> f.isFile && f.extension.equals("mp4", ignoreCase = true) } ?: return
        for (legacyFile in files) {
            if (legacyFile.absolutePath == activeRecordingPath) continue
            val existingDb = recordingDao.getRecordingByPath(legacyFile.absolutePath)
            val destination = File(targetDir, legacyFile.name)
            val moved = moveFilePreservingMetadata(legacyFile, destination) ?: continue
            if (existingDb != null) {
                recordingDao.updateRecording(
                    existingDb.copy(
                        filePath = moved.absolutePath,
                        isProtected = existingDb.isProtected || isProtected,
                        fileSizeBytes = if (moved.length() > 0L) moved.length() else existingDb.fileSizeBytes
                    )
                )
            }
        }
    }

    private fun isInDirectory(file: File, dir: File): Boolean {
        return try {
            file.parentFile?.canonicalPath == dir.canonicalPath
        } catch (_: Exception) {
            file.parentFile?.absolutePath == dir.absolutePath
        }
    }

    fun isIncidentFolderPath(filePath: String): Boolean {
        val parentName = File(filePath).parentFile?.name ?: return false
        return parentName == INCIDENTS_SUBDIR || parentName == LEGACY_INCIDENTS_DIR
    }

    fun getPlayableUri(file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun ensureStorageDirectories() {
        val root = getRydeCamRootDirectory()
        val normal = File(root, NORMAL_SUBDIR)
        val incidents = File(root, INCIDENTS_SUBDIR)
        if (!normal.exists()) normal.mkdirs()
        if (!incidents.exists()) incidents.mkdirs()
        ensureNoMediaFile(root)
        ensureNoMediaFile(normal)
        ensureNoMediaFile(incidents)
    }

    /**
     * App-specific external storage (`Android/data/<pkg>/files/RydeCam`) requires zero
     * runtime storage permissions on Android 10–16 (Scoped Storage) and stays hidden from
     * Gallery/MediaStore scanning. Falls back to internal `filesDir/RydeCam` if unmounted.
     */
    fun getRydeCamRootDirectory(): File {
        val baseDir = try {
            if (Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED) {
                context.getExternalFilesDir(null) ?: context.filesDir
            } else {
                context.filesDir
            }
        } catch (_: Exception) {
            context.filesDir
        }
        val root = File(baseDir, RYDECAM_ROOT_DIR)
        if (!root.exists()) {
            root.mkdirs()
        }
        ensureNoMediaFile(root)
        return root
    }

    fun getRecordingsDirectory(): File {
        val dir = File(getRydeCamRootDirectory(), NORMAL_SUBDIR)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        ensureNoMediaFile(dir)
        return dir
    }

    fun getIncidentRecordingsDirectory(): File {
        val dir = File(getRydeCamRootDirectory(), INCIDENTS_SUBDIR)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        ensureNoMediaFile(dir)
        return dir
    }

    private fun ensureNoMediaFile(dir: File) {
        try {
            val noMedia = File(dir, NO_MEDIA_FILE)
            if (!noMedia.exists()) {
                noMedia.createNewFile()
            }
        } catch (e: Exception) {
            Log.w(tag, "Unable to create .nomedia in ${dir.absolutePath}", e)
        }
    }

    private fun getAvailableStorageBytes(): Long {
        return try {
            val stat = StatFs(getRydeCamRootDirectory().absolutePath)
            stat.availableBytes
        } catch (e: Exception) {
            try {
                StatFs(context.filesDir.absolutePath).availableBytes
            } catch (_: Exception) {
                Long.MAX_VALUE
            }
        }
    }

    private suspend fun getCurrentEstimatedBytesPerSecond(): Long {
        val prefs = preferencesRepository.userPreferencesFlow.first()
        val is4k = prefs.videoResolution.equals("4K", ignoreCase = true)
        val base = if (is4k) bytesPerSecond4K else bytesPerSecond1080p
        return if (prefs.frontCameraEnabled) (base * 1.6).toLong() else base
    }

    companion object {
        const val RYDECAM_ROOT_DIR = "RydeCam"
        const val NORMAL_SUBDIR = "Normal"
        const val INCIDENTS_SUBDIR = "Incidents"
        private const val NO_MEDIA_FILE = ".nomedia"
        private const val LEGACY_NORMAL_DIR = "rydecam_recordings"
        private const val LEGACY_INCIDENTS_DIR = "rydecam_incidents"
    }
}
