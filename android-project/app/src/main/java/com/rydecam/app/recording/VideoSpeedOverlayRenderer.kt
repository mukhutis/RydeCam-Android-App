package com.rydecam.app.recording

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import androidx.camera.core.CameraEffect
import androidx.camera.effects.Frame
import androidx.camera.effects.OverlayEffect
import com.rydecam.app.location.GpsTelemetry
import java.io.Closeable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

/**
 * Burns live GPS speed, unit, timestamp, and coordinates directly onto recorded
 * CameraX VideoCapture frames using CameraX OverlayEffect (camera-effects 1.4.1).
 *
 * Targets [CameraEffect.VIDEO_CAPTURE] only so the live Compose HUD speedometer is
 * never duplicated, while every saved MP4 frame has a crisp, upright OSD stamp.
 */
class VideoSpeedOverlayRenderer(
    private val isEnabledProvider: () -> Boolean,
    private val telemetryProvider: () -> GpsTelemetry,
    private val speedUnitProvider: () -> String,
    private val onError: (Throwable) -> Unit = {}
) : Closeable {

    private val tag = "RydeCamVideoOverlay"
    private val handlerThread = HandlerThread("RydeCamVideoOverlay").apply { start() }
    private val handler = Handler(handlerThread.looper)

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(180, 0, 0, 0)
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(110, 34, 211, 238)
        style = Paint.Style.STROKE
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val speedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(34, 197, 94)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.LEFT
    }
    private val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(230, 226, 232, 240)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.LEFT
    }
    private val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(235, 255, 255, 255)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        textAlign = Paint.Align.RIGHT
    }
    private val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(220, 34, 211, 238)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
    }
    private val rect = RectF()
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    private val reusableDate = Date()
    private var lastSecondEpoch: Long = -1L
    private var cachedTimeText: String = ""
    @Volatile
    private var isClosed = false

    val overlayEffect: OverlayEffect = OverlayEffect(
        CameraEffect.VIDEO_CAPTURE,
        0,
        handler
    ) { throwable ->
        Log.e(tag, "OverlayEffect error", throwable)
        onError(throwable)
    }.apply {
        setOnDrawListener { frame ->
            drawOverlayFrame(frame)
        }
    }

    private fun drawOverlayFrame(frame: Frame): Boolean {
        if (isClosed) return false
        val canvas: Canvas = frame.overlayCanvas
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        if (!isEnabledProvider()) {
            return true
        }

        val bufW = if (canvas.width > 0) canvas.width.toFloat() else frame.size.width.toFloat()
        val bufH = if (canvas.height > 0) canvas.height.toFloat() else frame.size.height.toFloat()
        if (bufW <= 0f || bufH <= 0f) return true

        val rotation = ((frame.rotationDegrees % 360) + 360) % 360
        val swapped = rotation == 90 || rotation == 270
        val displayW = if (swapped) bufH else bufW
        val displayH = if (swapped) bufW else bufH

        val telemetry = telemetryProvider()
        val speedUnitPref = speedUnitProvider()
        val speedValueText = telemetry.getDisplaySpeed(speedUnitPref)
        val speedUnitText = telemetry.getDisplaySpeedUnit(speedUnitPref).uppercase(Locale.US)
        val isLocked = telemetry.isGpsLocked && !telemetry.isSignalStale
        val timeText = formatCurrentSecond()
        val coordsText = if (telemetry.latitude != null && telemetry.longitude != null) {
            String.format(Locale.US, "%.5f, %.5f", telemetry.latitude, telemetry.longitude)
        } else {
            "GPS ACQUIRING"
        }

        val refDim = min(displayW, displayH)
        val margin = refDim * 0.028f
        val padH = refDim * 0.022f
        val padV = refDim * 0.016f
        val speedTextSize = (refDim * 0.048f).coerceAtLeast(22f)
        val unitTextSize = (refDim * 0.022f).coerceAtLeast(11f)
        val metaTextSize = (refDim * 0.020f).coerceAtLeast(10f)
        val brandTextSize = (refDim * 0.018f).coerceAtLeast(9f)
        val cornerRadius = refDim * 0.014f
        val dotRadius = (refDim * 0.0085f).coerceAtLeast(4f)
        val strokeWidth = (refDim * 0.002f).coerceAtLeast(1f)

        speedPaint.textSize = speedTextSize
        speedPaint.color = if (isLocked) Color.rgb(34, 197, 94) else Color.rgb(245, 158, 11)
        unitPaint.textSize = unitTextSize
        metaPaint.textSize = metaTextSize
        brandPaint.textSize = brandTextSize
        borderPaint.strokeWidth = strokeWidth
        dotPaint.color = if (isLocked) Color.rgb(34, 197, 94) else Color.rgb(239, 68, 68)

        val lineGap = refDim * 0.006f
        val leftBlockHeight = speedPaint.descent() - speedPaint.ascent()
        val metaLineHeight = metaPaint.descent() - metaPaint.ascent()
        val brandLineHeight = brandPaint.descent() - brandPaint.ascent()
        val rightBlockHeight = brandLineHeight + lineGap + metaLineHeight + lineGap + metaLineHeight
        val contentHeight = maxOf(leftBlockHeight, rightBlockHeight)
        val barHeight = contentHeight + padV * 2f

        val barLeft = margin
        val barRight = displayW - margin
        val barBottom = displayH - margin
        val barTop = barBottom - barHeight

        canvas.save()
        // Pre-compensate buffer rotation so the burned-in OSD is always upright on playback.
        canvas.translate(bufW / 2f, bufH / 2f)
        canvas.rotate(-rotation.toFloat())
        canvas.translate(-displayW / 2f, -displayH / 2f)

        rect.set(barLeft, barTop, barRight, barBottom)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, barPaint)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, borderPaint)

        // Left side: GPS lock dot + speed numeral + unit
        val centerY = (barTop + barBottom) / 2f
        val dotCx = barLeft + padH + dotRadius
        canvas.drawCircle(dotCx, centerY, dotRadius, dotPaint)

        val speedX = dotCx + dotRadius + (padH * 0.7f)
        val speedBaseline = centerY - ((speedPaint.descent() + speedPaint.ascent()) / 2f)
        canvas.drawText(speedValueText, speedX, speedBaseline, speedPaint)

        val speedWidth = speedPaint.measureText(speedValueText)
        val unitX = speedX + speedWidth + (padH * 0.45f)
        canvas.drawText(speedUnitText, unitX, speedBaseline, unitPaint)

        // Right side: RYDECAM label + timestamp + GPS coordinates
        val rightX = barRight - padH
        val topTextY = barTop + padV - brandPaint.ascent()
        canvas.drawText("RYDECAM", rightX, topTextY, brandPaint)

        val midTextY = topTextY + brandPaint.descent() + lineGap - metaPaint.ascent()
        canvas.drawText(timeText, rightX, midTextY, metaPaint)

        val bottomTextY = midTextY + metaPaint.descent() + lineGap - metaPaint.ascent()
        canvas.drawText(coordsText, rightX, bottomTextY, metaPaint)

        canvas.restore()
        return true
    }

    private fun formatCurrentSecond(): String {
        val nowMillis = System.currentTimeMillis()
        val nowSec = nowMillis / 1000L
        if (nowSec != lastSecondEpoch) {
            lastSecondEpoch = nowSec
            reusableDate.time = nowMillis
            cachedTimeText = dateFormat.format(reusableDate)
        }
        return cachedTimeText
    }

    override fun close() {
        if (isClosed) return
        isClosed = true
        try {
            overlayEffect.close()
        } catch (e: Exception) {
            Log.w(tag, "Error closing OverlayEffect", e)
        }
        handlerThread.quitSafely()
    }
}
