package com.rydecam.app.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rydecam.app.RydeCamApplication
import com.rydecam.app.audio.SpeedAlertPlayer
import com.rydecam.app.settings.UserPreferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// Colors matched directly to the Node/Web SettingsModal Tailwind palette
private val PanelBg = Color(0xFF171717) // neutral-900
private val PanelBorder = Color(0xCC404040) // neutral-700/80
private val HeaderBg = Color(0xB30A0A0A) // neutral-950/70
private val CardBg = Color(0x990A0A0A) // neutral-950/60
private val CardInnerBg = Color(0xE6171717) // neutral-900/90
private val NeutralBorder = Color(0xFF262626) // neutral-800
private val NeutralButtonBg = Color(0xFF262626) // neutral-800
private val NeutralText = Color(0xFFD4D4D4) // neutral-300
private val NeutralMuted = Color(0xFFA3A3A3) // neutral-400
private val NeutralDim = Color(0xFF737373) // neutral-500

private val Cyan400 = Color(0xFF22D3EE)
private val Cyan500 = Color(0xFF06B6D4)
private val Cyan300 = Color(0xFF67E8F9)
private val Cyan950 = Color(0x99083344)
private val Cyan600 = Color(0xFF0891B2)

private val Emerald400 = Color(0xFF34D399)
private val Emerald500 = Color(0xFF10B981)
private val Emerald300 = Color(0xFF6EE7B7)
private val Emerald950 = Color(0x99022C22)
private val EmeraldBorder = Color(0x99059669)

private val Amber400 = Color(0xFFFBBF24)
private val Amber500 = Color(0xFFF59E0B)
private val Amber300 = Color(0xFFFCD34D)
private val Amber200 = Color(0xFFFDE68A)
private val Amber950 = Color(0x66451A03)
private val Amber950Strong = Color(0xB3451A03)
private val Amber900Border = Color(0x9978350F)
private val Amber600 = Color(0xFFD97706)

private val Red400 = Color(0xFFF87171)
private val Red200 = Color(0xFFFECACA)
private val Red950 = Color(0xCC450A0A)
private val Red800 = Color(0xFF991B1B)

private val Purple300 = Color(0xFFD8B4FE)
private val Purple950 = Color(0xFF3B0764)
private val Purple800 = Color(0xFF6B21A8)

private val Blue300 = Color(0xFF93C5FD)
private val Blue950 = Color(0xFF172554)
private val Blue800 = Color(0xFF1E40AF)

@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onTriggerPaywall: () -> Unit
) {
    val app = RydeCamApplication.instance
    val context = LocalContext.current
    val prefs by app.preferencesRepository.userPreferencesFlow.collectAsState(initial = UserPreferences())
    val entitlements by app.billingRepository.entitlements.collectAsState()
    val scope = rememberCoroutineScope()

    // Live hardware ambient light sensor (falls back smoothly to simulated or default reading)
    var hardwareLux by remember { mutableStateOf<Float?>(null) }
    var simulatedLux by remember { mutableStateOf<Float?>(null) }
    val activeLux = simulatedLux ?: hardwareLux ?: 120f
    val luxSource = when {
        simulatedLux != null -> "SIMULATED"
        hardwareLux != null -> "HARDWARE_SENSOR"
        else -> "CAMERA_OPTICAL"
    }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)
        val listener = if (sensorManager != null && lightSensor != null) {
            object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent?) {
                    val value = event?.values?.firstOrNull() ?: return
                    hardwareLux = value
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }.also { l ->
                sensorManager.registerListener(l, lightSensor, SensorManager.SENSOR_DELAY_NORMAL)
            }
        } else {
            null
        }
        onDispose {
            if (listener != null) {
                try {
                    sensorManager?.unregisterListener(listener)
                } catch (_: Exception) {
                }
            }
        }
    }

    // Keep AUTO night mode synchronized with live/simulated lux reading
    LaunchedEffect(activeLux, prefs.nightModePreference, prefs.autoNightLuxThreshold) {
        if (prefs.nightModePreference == "AUTO") {
            val shouldBeNight = activeLux <= prefs.autoNightLuxThreshold.toFloat()
            if (shouldBeNight != prefs.nightModeEnabled) {
                app.preferencesRepository.updateNightMode("AUTO", shouldBeNight)
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.90f))
            .safeDrawingPadding()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        val containerMaxWidth = maxWidth
        val outerPadding = if (containerMaxWidth >= 600.dp) 12.dp else 0.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(outerPadding),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 768.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PanelBg)
                    .border(1.dp, PanelBorder, RoundedCornerShape(16.dp))
            ) {
                // Modal Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(HeaderBg)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black)
                                .border(1.dp, Cyan500.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = "RydeCam",
                                tint = Cyan400,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "RYDECAM CONFIGURATION",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Automotive recording policies, quotas, and sensor calibration",
                                color = NeutralMuted,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(NeutralButtonBg)
                            .clickable(onClick = onNavigateBack),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Settings",
                            tint = NeutralText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HorizontalDivider(color = NeutralBorder)

                // Responsive Scrollable Settings Body
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    val bodyWidth = maxWidth
                    val isWide = bodyWidth >= 560.dp
                    val isMedium = bodyWidth >= 460.dp
                    val bodyPadding = if (isWide) 20.dp else 14.dp

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(bodyPadding),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        // PRO STATUS BANNER
                        ProStatusBanner(
                            isProUnlocked = entitlements.isProUnlocked,
                            isCompact = bodyWidth < 460.dp,
                            onClick = onTriggerPaywall
                        )

                        // SECTION 1: STORAGE QUOTA (FIFO AUTO-DELETION)
                        Column {
                            SettingsSectionHeader(
                                icon = Icons.Default.Storage,
                                title = "1. Storage Quota (FIFO Auto-Deletion)"
                            )
                            Text(
                                text = "When logical quota is reached, the oldest eligible unprotected recordings are deleted first. Protected incident clips are never deleted.",
                                color = NeutralMuted,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )

                            val quotas = listOf(8, 16, 32, 64)
                            if (isWide) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    quotas.forEach { quota ->
                                        QuotaOptionCard(
                                            modifier = Modifier.weight(1f),
                                            quota = quota,
                                            isSelected = prefs.storageQuotaGb == quota,
                                            isProOption = quota == 64,
                                            onClick = {
                                                if (quota == 64 && !entitlements.canUse64GbQuota) {
                                                    onTriggerPaywall()
                                                } else {
                                                    scope.launch { app.preferencesRepository.updateStorageQuota(quota) }
                                                }
                                            }
                                        )
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    quotas.chunked(2).forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            rowItems.forEach { quota ->
                                                QuotaOptionCard(
                                                    modifier = Modifier.weight(1f),
                                                    quota = quota,
                                                    isSelected = prefs.storageQuotaGb == quota,
                                                    isProOption = quota == 64,
                                                    onClick = {
                                                        if (quota == 64 && !entitlements.canUse64GbQuota) {
                                                            onTriggerPaywall()
                                                        } else {
                                                            scope.launch { app.preferencesRepository.updateStorageQuota(quota) }
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // SECTION 2: VIDEO RESOLUTION & DUAL CAMERA
                        Column {
                            SettingsSectionHeader(
                                icon = Icons.Default.Videocam,
                                title = "2. Video Resolution & Dual Camera"
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CardBg)
                                    .border(1.dp, NeutralBorder, RoundedCornerShape(12.dp))
                            ) {
                                // 1080p
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            scope.launch { app.preferencesRepository.updateVideoResolution("1080p") }
                                        }
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "1080p Full HD (30 FPS)",
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            SmallBadge(
                                                text = "Default / Free",
                                                bgColor = NeutralButtonBg,
                                                textColor = NeutralText
                                            )
                                        }
                                        Text(
                                            text = "Recommended for low battery drain, optimal temperature, and sustained reliability.",
                                            color = NeutralMuted,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            modifier = Modifier.padding(top = 3.dp)
                                        )
                                    }
                                    CustomRadioDot(
                                        selected = prefs.videoResolution == "1080p",
                                        accentColor = Cyan400
                                    )
                                }

                                HorizontalDivider(color = NeutralBorder.copy(alpha = 0.8f))

                                // 4K
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (!entitlements.canUse4kResolution) {
                                                onTriggerPaywall()
                                            } else {
                                                scope.launch { app.preferencesRepository.updateVideoResolution("4K") }
                                            }
                                        }
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "4K Ultra HD (3840×2160)",
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            ProBadge()
                                        }
                                        Text(
                                            text = "Crisp license-plate detail; queries device camera HAL for hardware encoder support.",
                                            color = NeutralMuted,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            modifier = Modifier.padding(top = 3.dp)
                                        )
                                    }
                                    CustomRadioDot(
                                        selected = prefs.videoResolution == "4K",
                                        accentColor = Amber400
                                    )
                                }

                                HorizontalDivider(color = NeutralBorder.copy(alpha = 0.8f))

                                // Dual Cabin / Front Camera
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "Dual Cabin / Front Camera",
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            ProBadge()
                                        }
                                        Text(
                                            text = "Simultaneous road and interior cabin selfie recording on supported concurrent cameras.",
                                            color = NeutralMuted,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            modifier = Modifier.padding(top = 3.dp)
                                        )
                                    }
                                    RydeCamToggleSwitch(
                                        checked = prefs.frontCameraEnabled,
                                        activeColor = Cyan500,
                                        onCheckedChange = { checked ->
                                            if (!entitlements.canUseFrontCamera && checked) {
                                                onTriggerPaywall()
                                            } else {
                                                scope.launch { app.preferencesRepository.updateFrontCameraEnabled(checked) }
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        // SECTION 3: G-SENSOR COLLISION DETECTION & ROLLING 60S BUFFER
                        Column {
                            SettingsSectionHeader(
                                icon = Icons.Default.Shield,
                                title = "3. G-Sensor Collision Detection & Rolling 60s Buffer"
                            )
                            Text(
                                text = "Isolates vehicle shocks using gravity filtering. On impact, retains the previous 60 seconds and 30 seconds post-event to protected storage.",
                                color = NeutralMuted,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CardBg)
                                    .border(1.dp, NeutralBorder, RoundedCornerShape(12.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                        Text(
                                            text = "Enable Collision Monitoring",
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Continuously monitors accelerometer vectors",
                                            color = NeutralMuted,
                                            fontSize = 12.sp
                                        )
                                    }
                                    RydeCamToggleSwitch(
                                        checked = prefs.accidentDetectionEnabled,
                                        activeColor = Emerald500,
                                        onCheckedChange = { checked ->
                                            scope.launch { app.preferencesRepository.updateAccidentDetection(checked) }
                                        }
                                    )
                                }

                                if (prefs.accidentDetectionEnabled) {
                                    HorizontalDivider(color = NeutralBorder.copy(alpha = 0.8f))
                                    Text(
                                        text = "Shock Trigger Sensitivity:",
                                        color = NeutralText,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )

                                    val sensitivities = listOf(
                                        Triple("LOW", "Low (3.5G)", "Heavy impacts only"),
                                        Triple("MEDIUM", "Med (2.5G)", "Standard collision"),
                                        Triple("HIGH", "High (1.8G)", "Firm road shocks")
                                    )
                                    ResponsiveThreeColumnGrid(
                                        isMultiColumn = isMedium,
                                        items = sensitivities
                                    ) { (level, label, desc), mod ->
                                        val selected = prefs.accidentSensitivity == level
                                        Column(
                                            modifier = mod
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (selected) Emerald950 else PanelBg)
                                                .border(
                                                    1.dp,
                                                    if (selected) Emerald500 else NeutralBorder,
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .clickable {
                                                    scope.launch { app.preferencesRepository.updateAccidentSensitivity(level) }
                                                }
                                                .padding(10.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (selected) Color.White else NeutralMuted,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = desc,
                                                color = NeutralDim,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // SECTION 4: SPEED UNITS & SEGMENT DURATION (side-by-side on wide screens)
                        if (isWide) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                SpeedUnitsCard(
                                    modifier = Modifier.weight(1f),
                                    speedUnit = prefs.speedUnit,
                                    gpsOverlayEnabled = prefs.gpsOverlayEnabled,
                                    onSelectUnit = { unit -> scope.launch { app.preferencesRepository.updateSpeedUnit(unit) } },
                                    onToggleGpsOverlay = { enabled -> scope.launch { app.preferencesRepository.updateGpsOverlay(enabled) } }
                                )
                                SegmentDurationCard(
                                    modifier = Modifier.weight(1f),
                                    segmentMinutes = prefs.segmentLengthMinutes,
                                    onSelectMinutes = { min -> scope.launch { app.preferencesRepository.updateSegmentLength(min) } }
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                SpeedUnitsCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    speedUnit = prefs.speedUnit,
                                    gpsOverlayEnabled = prefs.gpsOverlayEnabled,
                                    onSelectUnit = { unit -> scope.launch { app.preferencesRepository.updateSpeedUnit(unit) } },
                                    onToggleGpsOverlay = { enabled -> scope.launch { app.preferencesRepository.updateGpsOverlay(enabled) } }
                                )
                                SegmentDurationCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    segmentMinutes = prefs.segmentLengthMinutes,
                                    onSelectMinutes = { min -> scope.launch { app.preferencesRepository.updateSegmentLength(min) } }
                                )
                            }
                        }

                        // VEHICLE STEERING & ROAD TRAFFIC ORIENTATION
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(CardBg)
                                .border(1.dp, NeutralBorder, RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            val summaryText = "${if (prefs.driveSide == "RHD") "RHD Car" else "LHD Car"} · ${if (prefs.trafficSide == "LEFT") "Drive Left" else "Drive Right"}"
                            if (isWide) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    SettingsSectionHeader(
                                        icon = Icons.Default.SwapHoriz,
                                        title = "Vehicle Steering & Road Traffic Orientation",
                                        bottomPadding = 0,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    Text(
                                        text = summaryText,
                                        color = NeutralText,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    SettingsSectionHeader(
                                        icon = Icons.Default.SwapHoriz,
                                        title = "Vehicle Steering & Road Traffic Orientation",
                                        bottomPadding = 0
                                    )
                                    Text(
                                        text = summaryText,
                                        color = NeutralText,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // 1. Car Steering Position
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column {
                                    Text(
                                        text = "Car Steering Position (Cockpit Ergonomics)",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Moves HUD primary buttons (NAV, LOCK) and top bar status to the driver's seat side.",
                                        color = NeutralMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                ResponsiveTwoColumnGrid(
                                    isTwoColumn = isWide,
                                    first = { mod ->
                                        SelectableInfoCard(
                                            modifier = mod,
                                            title = "Left-Hand Drive (LHD)",
                                            subtitle = "Steering wheel & controls on Left",
                                            selected = prefs.driveSide != "RHD",
                                            accentColor = Cyan400,
                                            selectedBg = Cyan950,
                                            onClick = { scope.launch { app.preferencesRepository.updateDriveSide("LHD") } }
                                        )
                                    },
                                    second = { mod ->
                                        SelectableInfoCard(
                                            modifier = mod,
                                            title = "Right-Hand Drive (RHD)",
                                            subtitle = "Steering wheel & controls on Right",
                                            selected = prefs.driveSide == "RHD",
                                            accentColor = Cyan400,
                                            selectedBg = Cyan950,
                                            onClick = { scope.launch { app.preferencesRepository.updateDriveSide("RHD") } }
                                        )
                                    }
                                )
                            }

                            HorizontalDivider(color = NeutralBorder.copy(alpha = 0.8f))

                            // 2. Road Traffic Side
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Navigation,
                                            contentDescription = null,
                                            tint = Emerald400,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Road Traffic Side (Lanes & Signs)",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = "Adapts highway animations, oncoming headlights vs tail lights, roadside TSR speed signs, and route guidance.",
                                        color = NeutralMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                ResponsiveTwoColumnGrid(
                                    isTwoColumn = isWide,
                                    first = { mod ->
                                        SelectableInfoCard(
                                            modifier = mod,
                                            title = "Drive on the Right",
                                            subtitle = "Keep Right · Signs on Right (US, EU, CA)",
                                            selected = prefs.trafficSide != "LEFT",
                                            accentColor = Emerald400,
                                            selectedBg = Emerald950,
                                            onClick = { scope.launch { app.preferencesRepository.updateTrafficSide("RIGHT") } }
                                        )
                                    },
                                    second = { mod ->
                                        SelectableInfoCard(
                                            modifier = mod,
                                            title = "Drive on the Left",
                                            subtitle = "Keep Left · Signs on Left (UK, JP, AU, IN)",
                                            selected = prefs.trafficSide == "LEFT",
                                            accentColor = Emerald400,
                                            selectedBg = Emerald950,
                                            onClick = { scope.launch { app.preferencesRepository.updateTrafficSide("LEFT") } }
                                        )
                                    }
                                )
                            }
                        }

                        // SECTION 5: TRAFFIC SIGN RECOGNITION (TSR) & SPEED LIMIT ALERTS
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(CardBg)
                                .border(1.dp, NeutralBorder, RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    SettingsSectionHeader(
                                        icon = Icons.Default.Visibility,
                                        title = "5. Traffic Sign Recognition (TSR) & Speed Limit Alerts",
                                        bottomPadding = 0
                                    )
                                }
                                RydeCamToggleSwitch(
                                    checked = prefs.speedLimitAlertEnabled,
                                    activeColor = Cyan500,
                                    onCheckedChange = { enabled ->
                                        scope.launch { app.preferencesRepository.updateSpeedLimitAlertEnabled(enabled) }
                                    }
                                )
                            }

                            Text(
                                text = "Optical sign recognition identifies roadside speed limits. When your vehicle exceeds the posted limit, RydeCam warns you visually on the speedometer and plays acoustic alert chimes.",
                                color = NeutralMuted,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )

                            if (prefs.speedLimitAlertEnabled) {
                                HorizontalDivider(color = NeutralBorder.copy(alpha = 0.8f))

                                if (isMedium) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        AcousticBeepInfo(modifier = Modifier.weight(1f).padding(end = 10.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            TestChimeButton()
                                            RydeCamToggleSwitch(
                                                checked = prefs.speedLimitBeepEnabled,
                                                activeColor = Amber500,
                                                onCheckedChange = { enabled ->
                                                    scope.launch { app.preferencesRepository.updateSpeedLimitBeepEnabled(enabled) }
                                                }
                                            )
                                        }
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            AcousticBeepInfo(modifier = Modifier.weight(1f).padding(end = 10.dp))
                                            RydeCamToggleSwitch(
                                                checked = prefs.speedLimitBeepEnabled,
                                                activeColor = Amber500,
                                                onCheckedChange = { enabled ->
                                                    scope.launch { app.preferencesRepository.updateSpeedLimitBeepEnabled(enabled) }
                                                }
                                            )
                                        }
                                        TestChimeButton()
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Alert Sensitivity & Tolerance Threshold",
                                        color = NeutralText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val unitSuffix = if (prefs.speedUnit == "MPH") "mph" else "km/h"
                                    val tolerances = listOf(
                                        Triple(0, "Strict (+0)", "Instant alert"),
                                        Triple(5, "+5 $unitSuffix", "Standard buffer"),
                                        Triple(10, "+10 $unitSuffix", "Highway buffer")
                                    )
                                    ResponsiveThreeColumnGrid(
                                        isMultiColumn = isMedium,
                                        items = tolerances
                                    ) { (value, label, desc), mod ->
                                        val selected = prefs.speedLimitTolerance == value
                                        Column(
                                            modifier = mod
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (selected) Cyan500.copy(alpha = 0.2f) else PanelBg)
                                                .border(
                                                    1.dp,
                                                    if (selected) Cyan500 else NeutralBorder,
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .clickable {
                                                    scope.launch { app.preferencesRepository.updateSpeedLimitTolerance(value) }
                                                }
                                                .padding(8.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (selected) Cyan300 else NeutralMuted,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = desc,
                                                color = NeutralDim,
                                                fontSize = 9.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // SECTION 6: AMBIENT LIGHT DETECTION & NIGHT MODE
                        val isNight = prefs.nightModeEnabled
                        val nightModeBadgeText = when (prefs.nightModePreference) {
                            "AUTO" -> "AUTO (${if (isNight) "NIGHT" else "DAY"})"
                            else -> if (isNight) "ALWAYS NIGHT" else "ALWAYS DAY"
                        }
                        val nightAccent = if (isNight) Amber400 else Cyan400

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isNight) Amber950 else CardBg)
                                .border(
                                    1.dp,
                                    if (isNight) Amber500.copy(alpha = 0.7f) else NeutralBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (isMedium) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SettingsSectionHeader(
                                        icon = Icons.Default.DarkMode,
                                        title = "6. Ambient Light Detection & Night Mode",
                                        accentColor = nightAccent,
                                        bottomPadding = 0,
                                        modifier = Modifier.weight(1f)
                                    )
                                    NightModeStatusChip(
                                        text = nightModeBadgeText,
                                        isAuto = prefs.nightModePreference == "AUTO",
                                        isNight = isNight
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SettingsSectionHeader(
                                        icon = Icons.Default.DarkMode,
                                        title = "6. Ambient Light Detection & Night Mode",
                                        accentColor = nightAccent,
                                        bottomPadding = 0
                                    )
                                    NightModeStatusChip(
                                        text = nightModeBadgeText,
                                        isAuto = prefs.nightModePreference == "AUTO",
                                        isNight = isNight
                                    )
                                }
                            }

                            Text(
                                text = "RydeCam automatically senses ambient lighting using hardware light sensors, camera optical luminance analysis, and solar twilight coordinates to eliminate windshield glare at night and maximize daytime visibility.",
                                color = NeutralMuted,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )

                            // 3-Way Mode Selector
                            val modes = listOf(
                                NightModeOption("AUTO", "Auto Detect", "Sensor & Camera", Icons.Default.LightMode, Amber400),
                                NightModeOption("ALWAYS_OFF", "Always Day", "High Brightness", Icons.Default.LightMode, Cyan400),
                                NightModeOption("ALWAYS_ON", "Always Night", "Anti-Glare Amber", Icons.Default.DarkMode, Amber400)
                            )
                            ResponsiveThreeColumnGrid(
                                isMultiColumn = isMedium,
                                items = modes
                            ) { opt, mod ->
                                val selected = prefs.nightModePreference == opt.id
                                Column(
                                    modifier = mod
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            when {
                                                selected && isNight -> Amber950Strong
                                                selected -> Cyan950
                                                else -> PanelBg.copy(alpha = 0.85f)
                                            }
                                        )
                                        .border(
                                            1.dp,
                                            when {
                                                selected && isNight -> Amber400
                                                selected -> Cyan400
                                                else -> NeutralBorder
                                            },
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            val nextEnabled = when (opt.id) {
                                                "ALWAYS_ON" -> true
                                                "ALWAYS_OFF" -> false
                                                else -> activeLux <= prefs.autoNightLuxThreshold.toFloat()
                                            }
                                            scope.launch { app.preferencesRepository.updateNightMode(opt.id, nextEnabled) }
                                        }
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = opt.icon,
                                                contentDescription = null,
                                                tint = opt.iconColor,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = opt.label,
                                                color = when {
                                                    selected && isNight -> Amber200
                                                    selected -> Color.White
                                                    else -> NeutralMuted
                                                },
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = nightAccent,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = opt.subtitle,
                                        color = NeutralMuted,
                                        fontSize = 10.sp
                                    )
                                }
                            }

                            // Live Illuminance Diagnostic Gauge & Simulator
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isNight) Color.Black.copy(alpha = 0.7f) else CardInnerBg)
                                    .border(
                                        1.dp,
                                        if (isNight) Amber900Border else NeutralBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val sourceColors = when (luxSource) {
                                    "SIMULATED" -> Triple(Purple950, Purple300, Purple800)
                                    "HARDWARE_SENSOR" -> Triple(Emerald950, Emerald300, EmeraldBorder)
                                    "CAMERA_OPTICAL" -> Triple(Cyan950, Cyan300, Cyan600)
                                    else -> Triple(Blue950, Blue300, Blue800)
                                }

                                if (isMedium) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "LIVE ILLUMINANCE SENSOR:",
                                                color = NeutralText,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            SmallBadge(
                                                text = luxSource,
                                                bgColor = sourceColors.first,
                                                textColor = sourceColors.second,
                                                borderColor = sourceColors.third,
                                                mono = true
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "${activeLux.roundToInt()} LUX",
                                                color = if (isNight) Amber300 else Cyan300,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "(Threshold: ${prefs.autoNightLuxThreshold} lx)",
                                                color = NeutralDim,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "LIVE ILLUMINANCE SENSOR",
                                                color = NeutralText,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${activeLux.roundToInt()} LUX",
                                                color = if (isNight) Amber300 else Cyan300,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            SmallBadge(
                                                text = luxSource,
                                                bgColor = sourceColors.first,
                                                textColor = sourceColors.second,
                                                borderColor = sourceColors.third,
                                                mono = true
                                            )
                                            Text(
                                                text = "(Threshold: ${prefs.autoNightLuxThreshold} lx)",
                                                color = NeutralDim,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                }

                                // Lux Progress Bar with Threshold Marker
                                BoxWithConstraints(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(NeutralButtonBg)
                                ) {
                                    val barFraction = (activeLux / 100f).coerceIn(0.03f, 1f)
                                    val thresholdFraction = (prefs.autoNightLuxThreshold / 100f).coerceIn(0f, 1f)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(barFraction)
                                            .fillMaxHeight()
                                            .background(
                                                Brush.horizontalGradient(
                                                    colors = if (isNight) {
                                                        listOf(Amber600, Amber400)
                                                    } else {
                                                        listOf(Cyan600, Cyan400)
                                                    }
                                                )
                                            )
                                    )
                                    Box(
                                        modifier = Modifier
                                            .offset(x = maxWidth * thresholdFraction)
                                            .width(2.dp)
                                            .fillMaxHeight()
                                            .background(Red400)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("0 lx (Pitch Dark)", color = NeutralDim, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                                    Text("▲ Cutoff (${prefs.autoNightLuxThreshold} lx)", color = Red400, fontFamily = FontFamily.Monospace, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    Text("100+ lx (Daylight)", color = NeutralDim, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                                }

                                HorizontalDivider(color = NeutralBorder.copy(alpha = 0.8f))

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Night Mode Light Sensitivity Cutoff:",
                                        color = NeutralText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val thresholds = listOf(
                                        Triple(15, "15 Lux", "Dark night / Unlit tunnel"),
                                        Triple(25, "25 Lux", "Standard dusk / Light tunnel"),
                                        Triple(45, "45 Lux", "Overcast / Early twilight")
                                    )
                                    ResponsiveThreeColumnGrid(
                                        isMultiColumn = isMedium,
                                        items = thresholds
                                    ) { (luxVal, label, desc), mod ->
                                        val selected = prefs.autoNightLuxThreshold == luxVal
                                        Column(
                                            modifier = mod
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (selected) Cyan500.copy(alpha = 0.2f) else PanelBg)
                                                .border(
                                                    1.dp,
                                                    if (selected) Cyan500 else NeutralBorder,
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .clickable {
                                                    scope.launch { app.preferencesRepository.updateAutoNightLuxThreshold(luxVal) }
                                                }
                                                .padding(8.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (selected) Cyan300 else NeutralMuted,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = desc,
                                                color = NeutralDim,
                                                fontSize = 9.sp
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(color = NeutralBorder.copy(alpha = 0.8f))

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Light Simulator Test:",
                                        color = NeutralMuted,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp
                                    )
                                    if (isMedium) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            SimulatorChip(
                                                label = "Tunnel (8 Lux)",
                                                bgColor = NeutralButtonBg,
                                                textColor = Amber300,
                                                borderColor = PanelBorder,
                                                onClick = { simulatedLux = 8f }
                                            )
                                            SimulatorChip(
                                                label = "Sunlight (450 Lux)",
                                                bgColor = NeutralButtonBg,
                                                textColor = Cyan300,
                                                borderColor = PanelBorder,
                                                onClick = { simulatedLux = 450f }
                                            )
                                            if (simulatedLux != null) {
                                                SimulatorChip(
                                                    label = "Reset Sensor",
                                                    bgColor = Red950,
                                                    textColor = Red200,
                                                    borderColor = Red800,
                                                    icon = Icons.Default.Refresh,
                                                    onClick = { simulatedLux = null }
                                                )
                                            }
                                        }
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                SimulatorChip(
                                                    label = "Tunnel (8 Lux)",
                                                    bgColor = NeutralButtonBg,
                                                    textColor = Amber300,
                                                    borderColor = PanelBorder,
                                                    onClick = { simulatedLux = 8f }
                                                )
                                                SimulatorChip(
                                                    label = "Sunlight (450 Lux)",
                                                    bgColor = NeutralButtonBg,
                                                    textColor = Cyan300,
                                                    borderColor = PanelBorder,
                                                    onClick = { simulatedLux = 450f }
                                                )
                                            }
                                            if (simulatedLux != null) {
                                                SimulatorChip(
                                                    label = "Reset Sensor",
                                                    bgColor = Red950,
                                                    textColor = Red200,
                                                    borderColor = Red800,
                                                    icon = Icons.Default.Refresh,
                                                    onClick = { simulatedLux = null }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // SECTION 7: RECORD CABIN AUDIO
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(CardBg)
                                .border(1.dp, NeutralBorder, RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = null,
                                        tint = Cyan400,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "7. Record Cabin Audio",
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "Microphone permission requested only when enabled. Disabled by default for privacy.",
                                    color = NeutralMuted,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(top = 3.dp)
                                )
                            }
                            RydeCamToggleSwitch(
                                checked = prefs.audioRecordingEnabled,
                                activeColor = Emerald500,
                                onCheckedChange = { enabled ->
                                    scope.launch { app.preferencesRepository.updateAudioRecording(enabled) }
                                }
                            )
                        }

                        // DEVELOPER TESTING SANDBOX FOOTER
                        HorizontalDivider(color = NeutralBorder)
                        if (isMedium) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Developer Testing Sandbox:",
                                    color = NeutralDim,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = if (entitlements.isProUnlocked) "Simulate Free Tier" else "Simulate Google Play Pro Unlock",
                                    color = NeutralMuted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textDecoration = TextDecoration.Underline,
                                    modifier = Modifier.clickable {
                                        app.billingRepository.setSandboxProUnlocked(!entitlements.isProUnlocked)
                                    }
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Developer Testing Sandbox:",
                                    color = NeutralDim,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = if (entitlements.isProUnlocked) "Simulate Free Tier" else "Simulate Google Play Pro Unlock",
                                    color = NeutralMuted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textDecoration = TextDecoration.Underline,
                                    modifier = Modifier.clickable {
                                        app.billingRepository.setSandboxProUnlocked(!entitlements.isProUnlocked)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class NightModeOption(
    val id: String,
    val label: String,
    val subtitle: String,
    val icon: ImageVector,
    val iconColor: Color
)

@Composable
private fun ProStatusBanner(
    isProUnlocked: Boolean,
    isCompact: Boolean,
    onClick: () -> Unit
) {
    val bgColor = if (isProUnlocked) Emerald950 else Amber950
    val borderColor = if (isProUnlocked) EmeraldBorder else Amber600.copy(alpha = 0.6f)

    val infoContent: @Composable (Modifier) -> Unit = { mod ->
        Row(
            modifier = mod,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(42.dp)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black)
                        .border(1.dp, Amber500.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        tint = if (isProUnlocked) Emerald400 else Amber400,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Amber500),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isProUnlocked) "RYDECAM PRO UNLOCKED" else "UPGRADE TO RYDECAM PRO",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (isProUnlocked) {
                        SmallBadge(
                            text = "ACTIVE",
                            bgColor = Emerald500.copy(alpha = 0.2f),
                            textColor = Emerald300,
                            borderColor = Emerald500.copy(alpha = 0.5f)
                        )
                    }
                }
                Text(
                    text = if (isProUnlocked) {
                        "64 GB Quota, 4K UHD, and Front Cabin Dual-Camera recording active"
                    } else {
                        "Unlock 64GB storage quota, 4K Ultra HD video, and dual cabin recording"
                    },
                    color = NeutralMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }

    val actionButton: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Amber500.copy(alpha = 0.2f))
                .border(1.dp, Amber500.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Text(
                text = if (isProUnlocked) "Manage Plan" else "Unlock Pro",
                color = Amber300,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }

    if (isCompact) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(bgColor)
                .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            infoContent(Modifier.fillMaxWidth())
            actionButton()
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(bgColor)
                .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            infoContent(Modifier.weight(1f).padding(end = 12.dp))
            actionButton()
        }
    }
}

@Composable
private fun QuotaOptionCard(
    modifier: Modifier,
    quota: Int,
    isSelected: Boolean,
    isProOption: Boolean,
    onClick: () -> Unit
) {
    val roadTime = when (quota) {
        8 -> "~1 hour"
        16 -> "~2 hours"
        32 -> "~4 hours"
        else -> "~8+ hours road time"
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) Cyan950 else CardBg)
            .border(
                1.dp,
                if (isSelected) Cyan400 else NeutralBorder,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$quota GB",
                color = if (isSelected) Color.White else NeutralText,
                fontFamily = FontFamily.Monospace,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            if (isProOption) {
                ProBadge(compact = true)
            } else {
                Text("Free", color = NeutralDim, fontSize = 10.sp)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = roadTime,
            color = NeutralMuted,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun SpeedUnitsCard(
    modifier: Modifier,
    speedUnit: String,
    gpsOverlayEnabled: Boolean,
    onSelectUnit: (String) -> Unit,
    onToggleGpsOverlay: (Boolean) -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(CardBg)
            .border(1.dp, NeutralBorder, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column {
            Text("Speed & Distance Units", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text("Telemetry on HUD, video watermarks & trip odometer", color = NeutralMuted, fontSize = 11.sp)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UnitOptionButton(
                modifier = Modifier.weight(1f),
                title = "km/hr",
                subtitle = "Distance: km",
                selected = speedUnit == "KMH",
                onClick = { onSelectUnit("KMH") }
            )
            UnitOptionButton(
                modifier = Modifier.weight(1f),
                title = "m/hr",
                subtitle = "Distance: miles",
                selected = speedUnit == "MPH",
                onClick = { onSelectUnit("MPH") }
            )
        }
        HorizontalDivider(color = NeutralBorder.copy(alpha = 0.8f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text("Burn GPS Speed onto Video", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("Stamp speed, coordinates & time onto MP4 clips", color = NeutralMuted, fontSize = 10.sp)
            }
            RydeCamToggleSwitch(
                checked = gpsOverlayEnabled,
                activeColor = Cyan500,
                onCheckedChange = onToggleGpsOverlay
            )
        }
    }
}

@Composable
private fun UnitOptionButton(
    modifier: Modifier,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) Emerald500.copy(alpha = 0.2f) else PanelBg)
            .border(1.dp, if (selected) Emerald500 else NeutralBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = title,
            color = if (selected) Emerald300 else NeutralMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = subtitle,
            color = NeutralMuted,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun SegmentDurationCard(
    modifier: Modifier,
    segmentMinutes: Int,
    onSelectMinutes: (Int) -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(CardBg)
            .border(1.dp, NeutralBorder, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column {
            Text("Segment Duration", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text("File rotation interval", color = NeutralMuted, fontSize = 11.sp)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(1, 2, 3).forEach { min ->
                val selected = segmentMinutes == min
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) Cyan500.copy(alpha = 0.2f) else PanelBg)
                        .border(1.dp, if (selected) Cyan500 else NeutralBorder, RoundedCornerShape(8.dp))
                        .clickable { onSelectMinutes(min) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$min MIN",
                        color = if (selected) Cyan300 else NeutralMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectableInfoCard(
    modifier: Modifier,
    title: String,
    subtitle: String,
    selected: Boolean,
    accentColor: Color,
    selectedBg: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) selectedBg else PanelBg)
            .border(1.dp, if (selected) accentColor else NeutralBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = title,
                color = Color.White,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                color = NeutralMuted,
                fontSize = 10.sp
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun AcousticBeepInfo(modifier: Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Notifications,
            contentDescription = null,
            tint = Amber400,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text("Acoustic Warning Beeps", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text("Play dual-tone alert chime above the speed limit", color = NeutralMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun TestChimeButton() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var feedbackLabel by remember { mutableStateOf<String?>(null) }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (feedbackLabel != null) Amber950Strong else NeutralButtonBg)
            .border(
                1.dp,
                if (feedbackLabel != null) Amber500 else PanelBorder,
                RoundedCornerShape(6.dp)
            )
            .clickable {
                val status = SpeedAlertPlayer.playOverspeedChime(context, force = true)
                feedbackLabel = status
                scope.launch {
                    delay(1200L)
                    feedbackLabel = null
                }
            }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Notifications,
            contentDescription = null,
            tint = Amber400,
            modifier = Modifier.size(12.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = feedbackLabel ?: "Test Chime",
            color = if (feedbackLabel != null) Amber300 else NeutralText,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun NightModeStatusChip(
    text: String,
    isAuto: Boolean,
    isNight: Boolean
) {
    val (bg, fg, border) = when {
        isNight -> Triple(Amber500.copy(alpha = 0.2f), Amber300, Amber500.copy(alpha = 0.45f))
        isAuto -> Triple(Cyan500.copy(alpha = 0.2f), Cyan300, Cyan500.copy(alpha = 0.45f))
        else -> Triple(NeutralButtonBg, NeutralMuted, PanelBorder)
    }
    SmallBadge(
        text = text,
        bgColor = bg,
        textColor = fg,
        borderColor = border,
        mono = true
    )
}

@Composable
private fun SimulatorChip(
    label: String,
    bgColor: Color,
    textColor: Color,
    borderColor: Color,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(11.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Text(
            text = label,
            color = textColor,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun SettingsSectionHeader(
    icon: ImageVector,
    title: String,
    accentColor: Color = Cyan400,
    bottomPadding: Int = 8,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.padding(bottom = bottomPadding.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title.uppercase(),
            color = accentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
    }
}

@Composable
private fun <T> ResponsiveThreeColumnGrid(
    isMultiColumn: Boolean,
    items: List<T>,
    itemContent: @Composable (T, Modifier) -> Unit
) {
    if (isMultiColumn) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items.forEach { item ->
                itemContent(item, Modifier.weight(1f))
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { item ->
                itemContent(item, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun ResponsiveTwoColumnGrid(
    isTwoColumn: Boolean,
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit
) {
    if (isTwoColumn) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            first(Modifier.weight(1f))
            second(Modifier.weight(1f))
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            first(Modifier.fillMaxWidth())
            second(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun CustomRadioDot(
    selected: Boolean,
    accentColor: Color
) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(if (selected) accentColor.copy(alpha = 0.2f) else Color.Transparent)
            .border(1.5.dp, if (selected) accentColor else PanelBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
        }
    }
}

@Composable
private fun RydeCamToggleSwitch(
    checked: Boolean,
    activeColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Box(
        modifier = Modifier
            .width(44.dp)
            .height(24.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (checked) activeColor else NeutralButtonBg)
            .clickable { onCheckedChange(!checked) }
            .padding(2.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
private fun SmallBadge(
    text: String,
    bgColor: Color,
    textColor: Color,
    borderColor: Color? = null,
    mono: Boolean = false
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .then(
                if (borderColor != null) {
                    Modifier.border(1.dp, borderColor, RoundedCornerShape(4.dp))
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = textColor,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun ProBadge(compact: Boolean = false) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Amber500)
            .padding(horizontal = if (compact) 5.dp else 6.dp, vertical = 2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = Color.Black,
                modifier = Modifier.size(if (compact) 9.dp else 10.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = "PRO",
                color = Color.Black,
                fontSize = if (compact) 9.sp else 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
