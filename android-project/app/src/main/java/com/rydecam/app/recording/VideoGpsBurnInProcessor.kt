package com.rydecam.app.recording

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import com.rydecam.app.database.RecordingDao
import com.rydecam.app.storage.StorageQuotaManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Permanently burns frame-synchronized GPS speed (km/h), coordinates (lat/lon),
 * and timestamp directly into finalized MP4 video frames using AndroidX Media3
 * Transformer + BitmapOverlay.
 *
 * Runs asynchronously on a serial background queue after each segment closes so:
 *  - Active CameraX recording is never interrupted or degraded.
 *  - Original resolution, frame rate, quality, rotation, and audio are preserved.
 *  - Burned-in telemetry stays permanently visible in any external video player.
 */
@OptIn(UnstableApi::class)
class VideoGpsBurnInProcessor(
    private val context: Context,
    private val recordingDao: RecordingDao,
    private val storageQuotaManager: StorageQuotaManager,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {
    private val tag = "RydeCamGpsBurnIn"

    private data class BurnInJob(
        val recordingId: Long,
        val segmentStartElapsedNanos: Long,
        val segmentStartWallMillis: Long,
        val samples: List<GpsFrameSample>
    )

    private val queue = Channel<BurnInJob>(Channel.UNLIMITED)

    private val _activeBurnInRecordingIds = MutableStateFlow<Set<Long>>(emptySet())
    val activeBurnInRecordingIds: StateFlow<Set<Long>> = _activeBurnInRecordingIds.asStateFlow()

    init {
        scope.launch {
            for (job in queue) {
                try {
                    processJob(job)
                } catch (e: Exception) {
                    Log.e(tag, "Unexpected error burning GPS overlay for recording ${job.recordingId}", e)
                    _activeBurnInRecordingIds.update { it - job.recordingId }
                }
            }
        }
    }

    fun enqueueBurnIn(
        recordingId: Long,
        segmentStartElapsedNanos: Long,
        segmentStartWallMillis: Long,
        samples: List<GpsFrameSample>
    ) {
        _activeBurnInRecordingIds.update { it + recordingId }
        val job = BurnInJob(
            recordingId = recordingId,
            segmentStartElapsedNanos = segmentStartElapsedNanos,
            segmentStartWallMillis = segmentStartWallMillis,
            samples = samples
        )
        val result = queue.trySend(job)
        if (result.isFailure) {
            Log.w(tag, "Failed to enqueue GPS burn-in job for recording $recordingId")
            _activeBurnInRecordingIds.update { it - recordingId }
        }
    }

    private suspend fun processJob(job: BurnInJob) {
        var tempOutputFile: File? = null
        try {
            val recording = recordingDao.getRecordingById(job.recordingId)
            if (recording == null) {
                Log.w(tag, "Recording ${job.recordingId} no longer exists in DB; skipping GPS burn-in.")
                return
            }

            val sourceFile = File(recording.filePath)
            if (!sourceFile.exists() || sourceFile.length() <= 0L) {
                Log.w(tag, "Recording file missing or empty: ${recording.filePath}; skipping GPS burn-in.")
                return
            }

            val parentDir = sourceFile.parentFile ?: return
            tempOutputFile = File(parentDir, ".gps_burn_${sourceFile.name}")
            if (tempOutputFile.exists()) {
                tempOutputFile.delete()
            }

            storageQuotaManager.setBurnInActive(sourceFile.absolutePath, true)
            val (uprightW, uprightH) = readUprightVideoSize(sourceFile, recording.resolution)
            val overlay = FrameSyncedGpsBitmapOverlay(
                uprightWidth = uprightW,
                uprightHeight = uprightH,
                segmentStartElapsedNanos = job.segmentStartElapsedNanos,
                segmentStartWallMillis = job.segmentStartWallMillis,
                samples = job.samples
            )

            val succeeded = try {
                runTransformerExport(sourceFile, tempOutputFile, overlay)
            } finally {
                overlay.recycleBitmaps()
                storageQuotaManager.setBurnInActive(sourceFile.absolutePath, false)
            }

            if (succeeded && tempOutputFile.exists() && tempOutputFile.length() > 0L) {
                val replaced = storageQuotaManager.replaceRecordingFileAtomically(job.recordingId, tempOutputFile)
                if (replaced) {
                    val latest = recordingDao.getRecordingById(job.recordingId)
                    if (latest != null && latest.isProtected && !storageQuotaManager.isIncidentFolderPath(latest.filePath)) {
                        storageQuotaManager.moveRecordingToFolder(latest, toIncidents = true, incidentId = latest.incidentId)
                    }
                    storageQuotaManager.refreshStats()
                    Log.i(tag, "Permanently burned GPS overlay into ${sourceFile.name} (${uprightW}x${uprightH})")
                    tempOutputFile = null // Moved into final location
                } else {
                    Log.w(tag, "Atomic swap failed for ${sourceFile.name}; keeping original clip.")
                }
            } else {
                Log.w(tag, "GPS burn-in export did not succeed for ${sourceFile.name}; keeping original clip.")
            }
        } finally {
            tempOutputFile?.let {
                if (it.exists()) it.delete()
            }
            _activeBurnInRecordingIds.update { it - job.recordingId }
        }
    }

    private suspend fun runTransformerExport(
        sourceFile: File,
        outputFile: File,
        bitmapOverlay: BitmapOverlay
    ): Boolean {
        val resultDeferred = CompletableDeferred<Boolean>()
        var transformer: Transformer? = null

        val listener = object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                Log.d(tag, "Transformer completed: frames=${exportResult.videoFrameCount}, size=${exportResult.fileSizeBytes}")
                resultDeferred.complete(true)
            }

            override fun onError(
                composition: Composition,
                exportResult: ExportResult,
                exportException: ExportException
            ) {
                Log.e(tag, "Transformer error (${exportException.errorCodeName}): ${exportException.message}", exportException)
                resultDeferred.complete(false)
            }
        }

        // Media3 Transformer API calls must happen on a single Looper thread (Main).
        // Heavy decoding, OpenGL composition, and encoding run internally on background threads.
        withContext(Dispatchers.Main) {
            try {
                val overlayEffect = OverlayEffect(ImmutableList.of<TextureOverlay>(bitmapOverlay))
                val effects = Effects(
                    emptyList(),
                    ImmutableList.of<Effect>(overlayEffect)
                )
                val mediaItem = MediaItem.fromUri(Uri.fromFile(sourceFile))
                val editedMediaItem = EditedMediaItem.Builder(mediaItem)
                    .setRemoveAudio(false)
                    .setEffects(effects)
                    .build()

                transformer = Transformer.Builder(context)
                    .addListener(listener)
                    .build()

                transformer?.start(editedMediaItem, outputFile.absolutePath)
            } catch (e: Exception) {
                Log.e(tag, "Failed to start Media3 Transformer for ${sourceFile.name}", e)
                resultDeferred.complete(false)
            }
        }

        return resultDeferred.await()
    }

    private fun readUprightVideoSize(file: File, resolutionHint: String): Pair<Int, Int> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (width > 0 && height > 0) {
                if (rotation == 90 || rotation == 270) Pair(height, width) else Pair(width, height)
            } else {
                fallbackSize(resolutionHint)
            }
        } catch (e: Exception) {
            Log.w(tag, "Could not inspect video dimensions for ${file.name}; using resolution hint.", e)
            fallbackSize(resolutionHint)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun fallbackSize(resolutionHint: String): Pair<Int, Int> {
        return if (resolutionHint.contains("4K", ignoreCase = true)) Pair(3840, 2160) else Pair(1920, 1080)
    }

    /**
     * Renders a compact bottom-edge dashcam OSD bar synced to each frame's exact
     * presentation timestamp [presentationTimeUs]. Uses ping-pong bitmaps so Media3
     * uploads a fresh GL texture only when the rendered text changes.
     */
    private class FrameSyncedGpsBitmapOverlay(
        uprightWidth: Int,
        uprightHeight: Int,
        private val segmentStartElapsedNanos: Long,
        private val segmentStartWallMillis: Long,
        private val samples: List<GpsFrameSample>
    ) : BitmapOverlay() {

        private val refDim = min(uprightWidth, uprightHeight).toFloat().coerceAtLeast(360f)
        private val stripWidth = (uprightWidth * 0.94f).roundToInt().coerceAtLeast(320)
        private val padH = refDim * 0.024f
        private val padV = refDim * 0.018f
        private val speedTextSize = (refDim * 0.048f).coerceAtLeast(22f)
        private val unitTextSize = (refDim * 0.022f).coerceAtLeast(12f)
        private val metaTextSize = (refDim * 0.021f).coerceAtLeast(11f)
        private val brandTextSize = (refDim * 0.018f).coerceAtLeast(10f)
        private val lineGap = refDim * 0.006f
        private val dotRadius = (refDim * 0.0085f).coerceAtLeast(4f)
        private val shadowRadius = (refDim * 0.006f).coerceAtLeast(3f)
        private val shadowDy = (refDim * 0.002f).coerceAtLeast(1f)
        private val shadowColor = Color.argb(220, 0, 0, 0)
        private val outlineColor = Color.argb(200, 0, 0, 0)

        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            setShadowLayer(shadowRadius, 0f, shadowDy, shadowColor)
        }
        private val dotOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = outlineColor
            style = Paint.Style.STROKE
            strokeWidth = (refDim * 0.003f).coerceAtLeast(1.5f)
        }
        private val speedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
            textSize = speedTextSize
            setShadowLayer(shadowRadius, 0f, shadowDy, shadowColor)
        }
        private val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(245, 241, 245, 249)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
            textSize = unitTextSize
            setShadowLayer(shadowRadius, 0f, shadowDy, shadowColor)
        }
        private val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(250, 255, 255, 255)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
            textSize = metaTextSize
            setShadowLayer(shadowRadius, 0f, shadowDy, shadowColor)
        }
        private val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(245, 34, 211, 238)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
            textSize = brandTextSize
            setShadowLayer(shadowRadius, 0f, shadowDy, shadowColor)
        }
        private val textOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = outlineColor
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }

        private val stripHeight: Int = run {
            val leftH = speedPaint.descent() - speedPaint.ascent()
            val rightH = (brandPaint.descent() - brandPaint.ascent()) +
                lineGap +
                (metaPaint.descent() - metaPaint.ascent())
            (maxOf(leftH, rightH) + padV * 2f).roundToInt().coerceAtLeast(48)
        }

        private val bitmaps = arrayOf(
            Bitmap.createBitmap(stripWidth, stripHeight, Bitmap.Config.ARGB_8888),
            Bitmap.createBitmap(stripWidth, stripHeight, Bitmap.Config.ARGB_8888)
        )
        private val canvases = arrayOf(Canvas(bitmaps[0]), Canvas(bitmaps[1]))
        private var currentSlot = 0
        private var lastRenderedKey: String? = null
        private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        private val reusableDate = Date()

        private val overlaySettings: OverlaySettings = OverlaySettings.Builder()
            .setAlphaScale(1f)
            // NDC: (0, -0.94) pins bottom-center just above the bottom edge so road stays unobstructed
            .setBackgroundFrameAnchor(0f, -0.94f)
            .setOverlayFrameAnchor(0f, -1f)
            .build()

        override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings = overlaySettings

        override fun getBitmap(presentationTimeUs: Long): Bitmap {
            val safePtsUs = presentationTimeUs.coerceAtLeast(0L)
            val targetElapsedNanos = segmentStartElapsedNanos + (safePtsUs * 1_000L)
            val frameWallMillis = segmentStartWallMillis + (safePtsUs / 1_000L)

            val sample = GpsTrackRecorder.sampleAt(samples, targetElapsedNanos, frameWallMillis)

            val speedValue = if (sample.isGpsAvailable) {
                sample.speedKmh.roundToInt().coerceAtLeast(0).toString()
            } else {
                "--"
            }
            reusableDate.time = frameWallMillis
            val timeText = dateFormat.format(reusableDate)
            val coordsText = if (sample.isGpsAvailable && sample.latitude != null && sample.longitude != null) {
                String.format(Locale.US, "%.5f, %.5f", sample.latitude, sample.longitude)
            } else {
                "GPS UNAVAILABLE"
            }

            val renderKey = "${sample.isGpsAvailable}|$speedValue|$timeText|$coordsText"
            if (renderKey == lastRenderedKey) {
                return bitmaps[currentSlot]
            }

            lastRenderedKey = renderKey
            // Alternate bitmap slots so Media3 sees a new Bitmap reference and uploads the updated texture.
            currentSlot = 1 - currentSlot
            val bitmap = bitmaps[currentSlot]
            val canvas = canvases[currentSlot]

            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

            val centerY = stripHeight / 2f
            dotPaint.color = if (sample.isGpsAvailable) Color.rgb(34, 197, 94) else Color.rgb(239, 68, 68)
            speedPaint.color = if (sample.isGpsAvailable) Color.rgb(34, 197, 94) else Color.rgb(245, 158, 11)
            metaPaint.color = if (sample.isGpsAvailable) Color.argb(250, 255, 255, 255) else Color.rgb(245, 158, 11)

            val dotCx = padH + dotRadius
            canvas.drawCircle(dotCx, centerY, dotRadius, dotPaint)
            canvas.drawCircle(dotCx, centerY, dotRadius, dotOutlinePaint)

            val speedX = dotCx + dotRadius + (padH * 0.65f)
            val speedBaseline = centerY - ((speedPaint.descent() + speedPaint.ascent()) / 2f)
            drawOutlinedText(canvas, speedValue, speedX, speedBaseline, speedPaint)

            val speedWidth = speedPaint.measureText(speedValue)
            drawOutlinedText(canvas, "km/h", speedX + speedWidth + (padH * 0.35f), speedBaseline, unitPaint)

            val rightX = stripWidth - padH
            val topText = "RYDECAM  $timeText"
            val topY = padV - brandPaint.ascent()
            drawOutlinedText(canvas, topText, rightX, topY, brandPaint)

            val bottomY = topY + brandPaint.descent() + lineGap - metaPaint.ascent()
            drawOutlinedText(canvas, coordsText, rightX, bottomY, metaPaint)

            return bitmap
        }

        private fun drawOutlinedText(
            canvas: Canvas,
            text: String,
            x: Float,
            y: Float,
            fillPaint: Paint
        ) {
            textOutlinePaint.typeface = fillPaint.typeface
            textOutlinePaint.textAlign = fillPaint.textAlign
            textOutlinePaint.textSize = fillPaint.textSize
            textOutlinePaint.strokeWidth = (fillPaint.textSize * 0.14f).coerceAtLeast(2f)
            canvas.drawText(text, x, y, textOutlinePaint)
            canvas.drawText(text, x, y, fillPaint)
        }

        fun recycleBitmaps() {
            for (bmp in bitmaps) {
                if (!bmp.isRecycled) {
                    bmp.recycle()
                }
            }
        }
    }
}
