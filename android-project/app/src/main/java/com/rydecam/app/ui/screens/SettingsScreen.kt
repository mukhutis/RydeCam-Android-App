package com.rydecam.app.ui.screens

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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Notifications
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rydecam.app.R
import com.rydecam.app.RydeCamApplication
import com.rydecam.app.audio.SpeedAlertPlayer
import com.rydecam.app.settings.UserPreferences
import com.rydecam.app.theme.DayNightBasis
import com.rydecam.app.theme.DayNightModeController
import com.rydecam.app.theme.SolarCycleStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Colors matched directly to the Node/Web SettingsModal Tailwind palette
private val PanelBg = Color(0xFF171717) // neutral-900
private val PanelBorder = Color(0xCC404040) // neutral-700/80
private val HeaderBg = Color(0xB30A0A0A) // neutral-950/70
private val CardBg = Color(0x990A0A0A) // neutral-950/60
private val NeutralBorder = Color(0xFF262626) // neutral-800
private val NeutralButtonBg = Color(0xFF262626) // neutral-800
private val NeutralText = Color(0xFFD4D4D4) // neutral-300
private val NeutralMuted = Color(0xFFA3A3A3) // neutral-400
private val NeutralDim = Color(0xFF737373) // neutral-500

private val Cyan400 = Color(0xFF22D3EE)
private val Cyan500 = Color(0xFF06B6D4)
private val Cyan300 = Color(0xFF67E8F9)
private val Cyan950 = Color(0x99083344)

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
private val Amber600 = Color(0xFFD97706)

@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onTriggerPaywall: () -> Unit,
    onRequestLocationPermission: () -> Unit = {},
    onOpenAbout: () -> Unit = {}
) {
    val app = RydeCamApplication.instance
    val prefs by app.preferencesRepository.userPreferencesFlow.collectAsState(initial = UserPreferences())
    val dayNightState by app.dayNightModeController.state.collectAsState()
    val entitlements by app.billingRepository.entitlements.collectAsState()
    val scope = rememberCoroutineScope()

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
                                contentDescription = stringResource(R.string.app_name),
                                tint = Cyan400,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_title),
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.settings_subtitle),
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
                            contentDescription = stringResource(R.string.settings_close_desc),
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
                                title = stringResource(R.string.settings_storage_title)
                            )
                            Text(
                                text = stringResource(R.string.settings_storage_desc),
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

                        // SECTION: VIDEO RESOLUTION
                        Column {
                            SettingsSectionHeader(
                                icon = Icons.Default.Videocam,
                                title = stringResource(R.string.settings_resolution_title)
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
                                                text = stringResource(R.string.settings_resolution_1080p_title),
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            SmallBadge(
                                                text = stringResource(R.string.settings_resolution_default_badge),
                                                bgColor = NeutralButtonBg,
                                                textColor = NeutralText
                                            )
                                        }
                                        Text(
                                            text = stringResource(R.string.settings_resolution_1080p_desc),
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
                                                text = stringResource(R.string.settings_resolution_4k_title),
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            ProBadge()
                                        }
                                        Text(
                                            text = stringResource(R.string.settings_resolution_4k_desc),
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
                            }
                        }

                        // SECTION: DUAL CAMERA CONFIGURATION
                        Column {
                            SettingsSectionHeader(
                                icon = Icons.Default.CameraAlt,
                                title = stringResource(R.string.settings_dual_camera_title)
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CardBg)
                                    .border(1.dp, NeutralBorder, RoundedCornerShape(12.dp))
                            ) {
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
                                                text = stringResource(R.string.settings_dual_camera_label),
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            ProBadge()
                                        }
                                        Text(
                                            text = stringResource(R.string.settings_dual_camera_desc),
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
                                title = stringResource(R.string.settings_gsensor_title)
                            )
                            Text(
                                text = stringResource(R.string.settings_gsensor_desc),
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
                                            text = stringResource(R.string.settings_collision_enable_title),
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = stringResource(R.string.settings_collision_enable_desc),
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
                                        text = stringResource(R.string.settings_sensitivity_label),
                                        color = NeutralText,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )

                                    val sensitivities = listOf(
                                        Triple(
                                            "HIGH",
                                            stringResource(R.string.settings_sensitivity_high_label),
                                            stringResource(R.string.settings_sensitivity_high_desc)
                                        ),
                                        Triple(
                                            "MEDIUM",
                                            stringResource(R.string.settings_sensitivity_medium_label),
                                            stringResource(R.string.settings_sensitivity_medium_desc)
                                        ),
                                        Triple(
                                            "LOW",
                                            stringResource(R.string.settings_sensitivity_low_label),
                                            stringResource(R.string.settings_sensitivity_low_desc)
                                        )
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

                        // SPEED & DISTANCE UNITS
                        SpeedUnitsCard(
                            modifier = Modifier.fillMaxWidth(),
                            speedUnit = prefs.speedUnit,
                            gpsOverlayEnabled = prefs.gpsOverlayEnabled,
                            onSelectUnit = { unit -> scope.launch { app.preferencesRepository.updateSpeedUnit(unit) } },
                            onToggleGpsOverlay = { enabled -> scope.launch { app.preferencesRepository.updateGpsOverlay(enabled) } }
                        )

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
                            val orientationTitle = stringResource(R.string.settings_orientation_title)
                            val driveSideShort = stringResource(
                                if (prefs.driveSide == "RHD") R.string.settings_orientation_rhd_short
                                else R.string.settings_orientation_lhd_short
                            )
                            val trafficSideShort = stringResource(
                                if (prefs.trafficSide == "LEFT") R.string.settings_orientation_left_short
                                else R.string.settings_orientation_right_short
                            )
                            val summaryText = stringResource(
                                R.string.settings_orientation_summary,
                                driveSideShort,
                                trafficSideShort
                            )
                            if (isWide) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    SettingsSectionHeader(
                                        icon = Icons.Default.SwapHoriz,
                                        title = orientationTitle,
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
                                        title = orientationTitle,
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
                                        text = stringResource(R.string.settings_steering_title),
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_steering_desc),
                                        color = NeutralMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                ResponsiveTwoColumnGrid(
                                    isTwoColumn = isWide,
                                    first = { mod ->
                                        SelectableInfoCard(
                                            modifier = mod,
                                            title = stringResource(R.string.settings_steering_lhd_title),
                                            subtitle = stringResource(R.string.settings_steering_lhd_desc),
                                            selected = prefs.driveSide != "RHD",
                                            accentColor = Cyan400,
                                            selectedBg = Cyan950,
                                            onClick = { scope.launch { app.preferencesRepository.updateDriveSide("LHD") } }
                                        )
                                    },
                                    second = { mod ->
                                        SelectableInfoCard(
                                            modifier = mod,
                                            title = stringResource(R.string.settings_steering_rhd_title),
                                            subtitle = stringResource(R.string.settings_steering_rhd_desc),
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
                                            text = stringResource(R.string.settings_traffic_title),
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.settings_traffic_desc),
                                        color = NeutralMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                ResponsiveTwoColumnGrid(
                                    isTwoColumn = isWide,
                                    first = { mod ->
                                        SelectableInfoCard(
                                            modifier = mod,
                                            title = stringResource(R.string.settings_traffic_right_title),
                                            subtitle = stringResource(R.string.settings_traffic_right_desc),
                                            selected = prefs.trafficSide != "LEFT",
                                            accentColor = Emerald400,
                                            selectedBg = Emerald950,
                                            onClick = { scope.launch { app.preferencesRepository.updateTrafficSide("RIGHT") } }
                                        )
                                    },
                                    second = { mod ->
                                        SelectableInfoCard(
                                            modifier = mod,
                                            title = stringResource(R.string.settings_traffic_left_title),
                                            subtitle = stringResource(R.string.settings_traffic_left_desc),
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
                                        title = stringResource(R.string.settings_tsr_title),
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
                                text = stringResource(R.string.settings_tsr_desc),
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
                                        text = stringResource(R.string.settings_tolerance_label),
                                        color = NeutralText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val unitSuffix = stringResource(
                                        if (prefs.speedUnit == "MPH") R.string.unit_mph_short
                                        else R.string.unit_kmh_short
                                    )
                                    val tolerances = listOf(
                                        Triple(
                                            0,
                                            stringResource(R.string.settings_tolerance_strict),
                                            stringResource(R.string.settings_tolerance_strict_desc)
                                        ),
                                        Triple(
                                            5,
                                            stringResource(R.string.settings_tolerance_plus_5, unitSuffix),
                                            stringResource(R.string.settings_tolerance_standard_desc)
                                        ),
                                        Triple(
                                            10,
                                            stringResource(R.string.settings_tolerance_plus_10, unitSuffix),
                                            stringResource(R.string.settings_tolerance_highway_desc)
                                        )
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

                        // SECTION: DAY / NIGHT MODE (SUNRISE & SUNSET ONLY)
                        val isNight = dayNightState.isNightMode
                        val selectedMode = dayNightState.preference
                        val dayNightTitle = stringResource(R.string.settings_day_night_title)
                        val nightModeBadgeText = when (selectedMode) {
                            DayNightModeController.MODE_AUTO -> stringResource(
                                R.string.settings_day_night_badge_auto,
                                stringResource(
                                    if (isNight) R.string.settings_day_night_night_short
                                    else R.string.settings_day_night_day_short
                                )
                            )
                            DayNightModeController.MODE_ALWAYS_NIGHT -> stringResource(R.string.settings_day_night_badge_always_night)
                            else -> stringResource(R.string.settings_day_night_badge_always_day)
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
                                        icon = if (isNight) Icons.Default.DarkMode else Icons.Default.LightMode,
                                        title = dayNightTitle,
                                        accentColor = nightAccent,
                                        bottomPadding = 0,
                                        modifier = Modifier.weight(1f)
                                    )
                                    NightModeStatusChip(
                                        text = nightModeBadgeText,
                                        isAuto = selectedMode == DayNightModeController.MODE_AUTO,
                                        isNight = isNight
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SettingsSectionHeader(
                                        icon = if (isNight) Icons.Default.DarkMode else Icons.Default.LightMode,
                                        title = dayNightTitle,
                                        accentColor = nightAccent,
                                        bottomPadding = 0
                                    )
                                    NightModeStatusChip(
                                        text = nightModeBadgeText,
                                        isAuto = selectedMode == DayNightModeController.MODE_AUTO,
                                        isNight = isNight
                                    )
                                }
                            }

                            Text(
                                text = stringResource(R.string.settings_day_night_desc),
                                color = NeutralMuted,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )

                            // 3-Way Mode Selector
                            val modes = listOf(
                                NightModeOption(
                                    DayNightModeController.MODE_AUTO,
                                    stringResource(R.string.settings_day_night_mode_auto),
                                    stringResource(R.string.settings_day_night_mode_auto_desc),
                                    Icons.Default.LightMode,
                                    Amber400
                                ),
                                NightModeOption(
                                    DayNightModeController.MODE_ALWAYS_DAY,
                                    stringResource(R.string.settings_day_night_mode_day),
                                    stringResource(R.string.settings_day_night_mode_day_desc),
                                    Icons.Default.LightMode,
                                    Cyan400
                                ),
                                NightModeOption(
                                    DayNightModeController.MODE_ALWAYS_NIGHT,
                                    stringResource(R.string.settings_day_night_mode_night),
                                    stringResource(R.string.settings_day_night_mode_night_desc),
                                    Icons.Default.DarkMode,
                                    Amber400
                                )
                            )
                            ResponsiveThreeColumnGrid(
                                isMultiColumn = isMedium,
                                items = modes
                            ) { opt, mod ->
                                val selected = selectedMode == opt.id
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
                                            scope.launch {
                                                app.dayNightModeController.setMode(opt.id)
                                            }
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

                            // Solar Schedule Summary / Location Permission Fallback
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(PanelBg.copy(alpha = 0.85f))
                                    .border(1.dp, NeutralBorder, RoundedCornerShape(10.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val unknownTime = stringResource(R.string.common_unknown_speed)
                                val scheduleText = when (dayNightState.solarStatus) {
                                    SolarCycleStatus.POLAR_DAY -> stringResource(R.string.settings_solar_polar_day, dayNightState.zoneId)
                                    SolarCycleStatus.POLAR_NIGHT -> stringResource(R.string.settings_solar_polar_night, dayNightState.zoneId)
                                    SolarCycleStatus.NORMAL -> stringResource(
                                        R.string.settings_solar_normal,
                                        dayNightState.sunriseFormatted ?: unknownTime,
                                        dayNightState.sunsetFormatted ?: unknownTime,
                                        dayNightState.zoneId
                                    )
                                    SolarCycleStatus.FALLBACK_SCHEDULE -> stringResource(R.string.settings_solar_fallback, dayNightState.zoneId)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = scheduleText,
                                        color = if (dayNightState.isUsingFallbackSchedule) Amber300 else NeutralText,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                when (dayNightState.basis) {
                                    DayNightBasis.FALLBACK_NO_PERMISSION -> {
                                        Text(
                                            text = stringResource(R.string.settings_solar_no_permission),
                                            color = NeutralMuted,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp
                                        )
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 4.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Cyan950)
                                                .border(1.dp, Cyan400, RoundedCornerShape(8.dp))
                                                .clickable(onClick = onRequestLocationPermission)
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.settings_solar_enable_location),
                                                color = Cyan300,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    DayNightBasis.FALLBACK_NO_LOCATION -> {
                                        Text(
                                            text = stringResource(R.string.settings_solar_no_location),
                                            color = NeutralMuted,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp
                                        )
                                    }
                                    DayNightBasis.SOLAR_LOCATION -> {
                                        Text(
                                            text = stringResource(R.string.settings_solar_location_basis, dayNightState.localDate),
                                            color = NeutralDim,
                                            fontSize = 11.sp
                                        )
                                    }
                                    DayNightBasis.MANUAL_DAY -> {
                                        Text(
                                            text = stringResource(R.string.settings_solar_manual_day),
                                            color = NeutralDim,
                                            fontSize = 11.sp
                                        )
                                    }
                                    DayNightBasis.MANUAL_NIGHT -> {
                                        Text(
                                            text = stringResource(R.string.settings_solar_manual_night),
                                            color = NeutralDim,
                                            fontSize = 11.sp
                                        )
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
                                        text = stringResource(R.string.settings_audio_title),
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.settings_audio_desc),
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

                        // ABOUT RYDECAM ENTRY
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(CardBg)
                                .border(1.dp, NeutralBorder, RoundedCornerShape(12.dp))
                                .clickable(onClick = onOpenAbout)
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = Cyan400,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.settings_about_title),
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_about_subtitle),
                                        color = NeutralMuted,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = NeutralDim,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // DEVELOPER TESTING SANDBOX FOOTER
                        HorizontalDivider(color = NeutralBorder)
                        val sandboxLabel = stringResource(R.string.settings_sandbox_label)
                        val sandboxActionLabel = stringResource(
                            if (entitlements.isProUnlocked) R.string.settings_sandbox_simulate_free
                            else R.string.settings_sandbox_simulate_pro
                        )
                        if (isMedium) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = sandboxLabel,
                                    color = NeutralDim,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = sandboxActionLabel,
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
                                    text = sandboxLabel,
                                    color = NeutralDim,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = sandboxActionLabel,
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
                        text = stringResource(
                            if (isProUnlocked) R.string.settings_pro_unlocked_title
                            else R.string.settings_pro_upgrade_title
                        ),
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (isProUnlocked) {
                        SmallBadge(
                            text = stringResource(R.string.settings_pro_active_badge),
                            bgColor = Emerald500.copy(alpha = 0.2f),
                            textColor = Emerald300,
                            borderColor = Emerald500.copy(alpha = 0.5f)
                        )
                    }
                }
                Text(
                    text = stringResource(
                        if (isProUnlocked) R.string.settings_pro_unlocked_desc
                        else R.string.settings_pro_upgrade_desc
                    ),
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
                text = stringResource(
                    if (isProUnlocked) R.string.settings_pro_manage_plan
                    else R.string.settings_pro_unlock
                ),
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
    val roadTime = stringResource(
        when (quota) {
            8 -> R.string.settings_quota_1h
            16 -> R.string.settings_quota_2h
            32 -> R.string.settings_quota_4h
            else -> R.string.settings_quota_8h
        }
    )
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
                text = stringResource(R.string.settings_quota_gb, quota),
                color = if (isSelected) Color.White else NeutralText,
                fontFamily = FontFamily.Monospace,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            if (isProOption) {
                ProBadge(compact = true)
            } else {
                Text(stringResource(R.string.common_free), color = NeutralDim, fontSize = 10.sp)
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
            Text(stringResource(R.string.settings_units_title), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.settings_units_desc), color = NeutralMuted, fontSize = 11.sp)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UnitOptionButton(
                modifier = Modifier.weight(1f),
                title = stringResource(R.string.unit_kmh),
                subtitle = stringResource(R.string.settings_units_km_subtitle),
                selected = speedUnit == "KMH",
                onClick = { onSelectUnit("KMH") }
            )
            UnitOptionButton(
                modifier = Modifier.weight(1f),
                title = stringResource(R.string.unit_mph),
                subtitle = stringResource(R.string.settings_units_mi_subtitle),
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
                Text(stringResource(R.string.settings_gps_overlay_title), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.settings_gps_overlay_desc), color = NeutralMuted, fontSize = 10.sp)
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
            Text(stringResource(R.string.settings_beep_title), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.settings_beep_desc), color = NeutralMuted, fontSize = 11.sp)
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
            text = feedbackLabel ?: stringResource(R.string.settings_test_chime),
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
                text = stringResource(R.string.common_pro),
                color = Color.Black,
                fontSize = if (compact) 9.sp else 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
