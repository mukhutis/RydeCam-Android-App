package com.rydecam.app.storage

data class StorageStats(
    val quotaBytes: Long,
    val usedBytes: Long,
    val protectedBytes: Long,
    val unprotectedBytes: Long,
    val freeDeviceBytes: Long,
    val safetyMarginBytes: Long,
    val estimatedRemainingSeconds: Long,
    val isQuotaExhausted: Boolean,
    val isProtectedOverflow: Boolean,
    val effectiveQuotaBytes: Long = quotaBytes,
    val isCappedByDeviceStorage: Boolean = false
) {
    private val activeQuotaBytes: Long
        get() = if (effectiveQuotaBytes > 0L) effectiveQuotaBytes else quotaBytes

    val usagePercentage: Float
        get() = if (activeQuotaBytes > 0) (usedBytes.toFloat() / activeQuotaBytes.toFloat()).coerceIn(0f, 1f) else 0f

    val protectedPercentage: Float
        get() = if (activeQuotaBytes > 0) (protectedBytes.toFloat() / activeQuotaBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class StorageAllocationCheck(
    val canAllocate: Boolean,
    val quotaGb: Int,
    val quotaBytes: Long,
    val usedByAppBytes: Long,
    val freeDeviceBytes: Long,
    val safetyMarginBytes: Long,
    val shortfallBytes: Long
)

sealed class StorageAlert {
    data class ApproachingQuota(val usedPercent: Int) : StorageAlert()
    object OldestSegmentPurged : StorageAlert()
    data class ProtectedStorageFull(val message: String) : StorageAlert()
    data class LowDeviceStorage(val freeMb: Long) : StorageAlert()
}
