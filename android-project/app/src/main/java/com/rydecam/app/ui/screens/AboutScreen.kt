package com.rydecam.app.ui.screens

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.pm.PackageInfoCompat
import com.rydecam.app.R

private val AboutPanelBg = Color(0xFF171717)
private val AboutPanelBorder = Color(0xCC404040)
private val AboutHeaderBg = Color(0xB30A0A0A)
private val AboutCardBg = Color(0x990A0A0A)
private val AboutNeutralBorder = Color(0xFF262626)
private val AboutNeutralButtonBg = Color(0xFF262626)
private val AboutNeutralText = Color(0xFFD4D4D4)
private val AboutNeutralMuted = Color(0xFFA3A3A3)
private val AboutNeutralDim = Color(0xFF737373)
private val AboutCyan400 = Color(0xFF22D3EE)
private val AboutCyan500 = Color(0xFF06B6D4)
private val AboutCyan950 = Color(0x80083344)

private data class AboutFeatureItem(
    val icon: ImageVector,
    val labelRes: Int
)

private data class OpenSourceLicenceEntry(
    val name: String,
    val licence: String,
    val artifacts: String
)

private val ANDROID_OPEN_SOURCE_LICENCES = listOf(
    OpenSourceLicenceEntry(
        name = "AndroidX Core KTX",
        licence = "Apache License 2.0",
        artifacts = "androidx.core:core-ktx"
    ),
    OpenSourceLicenceEntry(
        name = "AndroidX Lifecycle",
        licence = "Apache License 2.0",
        artifacts = "lifecycle-runtime-ktx, lifecycle-viewmodel-compose"
    ),
    OpenSourceLicenceEntry(
        name = "AndroidX Activity Compose",
        licence = "Apache License 2.0",
        artifacts = "androidx.activity:activity-compose"
    ),
    OpenSourceLicenceEntry(
        name = "Jetpack Compose & Material 3",
        licence = "Apache License 2.0",
        artifacts = "compose-bom, ui, ui-graphics, ui-tooling-preview, material3, material-icons-extended"
    ),
    OpenSourceLicenceEntry(
        name = "AndroidX CameraX",
        licence = "Apache License 2.0",
        artifacts = "camera-core, camera-camera2, camera-lifecycle, camera-video, camera-view"
    ),
    OpenSourceLicenceEntry(
        name = "AndroidX Media3",
        licence = "Apache License 2.0",
        artifacts = "media3-exoplayer, media3-ui, media3-transformer, media3-effect, media3-common"
    ),
    OpenSourceLicenceEntry(
        name = "AndroidX Room",
        licence = "Apache License 2.0",
        artifacts = "room-runtime, room-ktx, room-compiler"
    ),
    OpenSourceLicenceEntry(
        name = "AndroidX DataStore Preferences",
        licence = "Apache License 2.0",
        artifacts = "datastore-preferences"
    ),
    OpenSourceLicenceEntry(
        name = "Kotlin & Coroutines",
        licence = "Apache License 2.0",
        artifacts = "kotlin-stdlib, kotlinx-coroutines-android"
    ),
    OpenSourceLicenceEntry(
        name = "Kotlin Symbol Processing (KSP)",
        licence = "Apache License 2.0",
        artifacts = "com.google.devtools.ksp"
    )
)

private val ANDROID_PROPRIETARY_SDKS = listOf(
    OpenSourceLicenceEntry(
        name = "Google Play Services Location",
        licence = "Android Software Development Kit Terms",
        artifacts = "com.google.android.gms:play-services-location"
    ),
    OpenSourceLicenceEntry(
        name = "Google Play Billing Library",
        licence = "Google Play Billing Library Terms",
        artifacts = "com.android.billingclient:billing-ktx"
    ),
    OpenSourceLicenceEntry(
        name = "Google ML Kit Text Recognition",
        licence = "ML Kit Terms of Service",
        artifacts = "com.google.mlkit:text-recognition"
    )
)

@Composable
fun AboutScreen(
    onNavigateBack: () -> Unit,
    onCloseAll: () -> Unit = onNavigateBack
) {
    val context = LocalContext.current
    var showLicences by remember { mutableStateOf(false) }
    var comingSoonMessage by remember { mutableStateOf<String?>(null) }

    val versionInfo = remember(context) {
        try {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            val name = packageInfo.versionName ?: ""
            val code = PackageInfoCompat.getLongVersionCode(packageInfo)
            name to code
        } catch (_: Exception) {
            "" to 0L
        }
    }

    val features = remember {
        listOf(
            AboutFeatureItem(Icons.Default.Videocam, R.string.about_feature_recording),
            AboutFeatureItem(Icons.Default.LocationOn, R.string.about_feature_gps),
            AboutFeatureItem(Icons.Default.ContentCut, R.string.about_feature_segmentation),
            AboutFeatureItem(Icons.Default.DarkMode, R.string.about_feature_day_night),
            AboutFeatureItem(Icons.Default.Storage, R.string.about_feature_storage)
        )
    }

    BackHandler(enabled = showLicences) {
        showLicences = false
    }

    val privacyPolicyLabel = stringResource(R.string.about_privacy_policy)
    val eulaLabel = stringResource(R.string.about_eula)
    val comingSoonPrivacy = stringResource(R.string.about_coming_soon_format, privacyPolicyLabel)
    val comingSoonEula = stringResource(R.string.about_coming_soon_format, eulaLabel)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.90f))
            .safeDrawingPadding()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        val outerPadding = if (maxWidth >= 600.dp) 12.dp else 0.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(outerPadding),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 672.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(AboutPanelBg)
                    .border(1.dp, AboutPanelBorder, RoundedCornerShape(16.dp))
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AboutHeaderBg)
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
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(AboutNeutralButtonBg)
                                .clickable {
                                    if (showLicences) {
                                        showLicences = false
                                    } else {
                                        onNavigateBack()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.about_back_desc),
                                tint = AboutNeutralText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(
                                    if (showLicences) R.string.about_licences_title
                                    else R.string.about_title
                                ),
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (showLicences) {
                                Text(
                                    text = stringResource(R.string.about_licences_subtitle),
                                    color = AboutNeutralMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(AboutNeutralButtonBg)
                            .clickable(onClick = onCloseAll),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.about_close_desc),
                            tint = AboutNeutralText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HorizontalDivider(color = AboutNeutralBorder)

                if (!showLicences) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        // A. App identity (centred)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color(0xFF0A0A0C))
                                    .border(1.dp, AboutCyan500.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_launcher_foreground),
                                    contentDescription = stringResource(R.string.app_name),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = stringResource(R.string.app_name),
                                color = Color.White,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = stringResource(R.string.about_tagline),
                                color = AboutCyan400,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            // B. Dynamic application version from PackageManager
                            if (versionInfo.first.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(AboutCardBg)
                                        .border(1.dp, AboutNeutralBorder, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.about_version_format,
                                            versionInfo.first,
                                            versionInfo.second
                                        ),
                                        color = AboutNeutralMuted,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = stringResource(R.string.about_description),
                                color = AboutNeutralText,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.widthIn(max = 520.dp)
                            )
                        }

                        // C. Key features (implemented only)
                        Column {
                            AboutSectionHeader(
                                icon = Icons.Default.Videocam,
                                title = stringResource(R.string.about_features_heading)
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(AboutCardBg)
                                    .border(1.dp, AboutNeutralBorder, RoundedCornerShape(12.dp))
                            ) {
                                features.forEachIndexed { index, feature ->
                                    if (index > 0) {
                                        HorizontalDivider(color = AboutNeutralBorder.copy(alpha = 0.8f))
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(AboutCyan950)
                                                .border(1.dp, AboutCyan500.copy(alpha = 0.25f), RoundedCornerShape(8.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = feature.icon,
                                                contentDescription = null,
                                                tint = AboutCyan400,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = stringResource(feature.labelRes),
                                            color = AboutNeutralText,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        }

                        // D. Developer information
                        Column {
                            AboutSectionHeader(
                                icon = Icons.Default.Person,
                                title = stringResource(R.string.about_developer_heading)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(AboutCardBg)
                                    .border(1.dp, AboutNeutralBorder, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.about_developer_format,
                                        stringResource(R.string.about_developer_name)
                                    ),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        // E. Legal & information links
                        Column {
                            AboutSectionHeader(
                                icon = Icons.Default.Gavel,
                                title = stringResource(R.string.about_legal_heading)
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(AboutCardBg)
                                    .border(1.dp, AboutNeutralBorder, RoundedCornerShape(12.dp))
                            ) {
                                AboutLinkRow(
                                    icon = Icons.Default.Policy,
                                    title = privacyPolicyLabel,
                                    onClick = { comingSoonMessage = comingSoonPrivacy }
                                )
                                HorizontalDivider(color = AboutNeutralBorder.copy(alpha = 0.8f))
                                AboutLinkRow(
                                    icon = Icons.Default.Description,
                                    title = eulaLabel,
                                    onClick = { comingSoonMessage = comingSoonEula }
                                )
                                HorizontalDivider(color = AboutNeutralBorder.copy(alpha = 0.8f))
                                AboutLinkRow(
                                    icon = Icons.Default.Code,
                                    title = stringResource(R.string.about_open_source_licences),
                                    onClick = {
                                        comingSoonMessage = null
                                        showLicences = true
                                    }
                                )
                            }

                            if (comingSoonMessage != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AboutCardBg)
                                        .border(1.dp, AboutPanelBorder, RoundedCornerShape(10.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = comingSoonMessage ?: "",
                                        color = AboutNeutralText,
                                        fontSize = 12.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.about_close_desc),
                                        tint = AboutNeutralMuted,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { comingSoonMessage = null }
                                    )
                                }
                            }
                        }

                        // F. Subtle copyright notice
                        Text(
                            text = stringResource(R.string.about_copyright),
                            color = AboutNeutralDim,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 6.dp)
                        )
                    }
                } else {
                    // Reused modal shell for Open-source Licences
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AboutSectionHeader(
                            icon = Icons.Default.Code,
                            title = stringResource(R.string.about_licences_oss_heading)
                        )
                        ANDROID_OPEN_SOURCE_LICENCES.forEach { entry ->
                            LicenceEntryCard(entry = entry)
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        AboutSectionHeader(
                            icon = Icons.Default.Description,
                            title = stringResource(R.string.about_licences_sdk_heading)
                        )
                        ANDROID_PROPRIETARY_SDKS.forEach { entry ->
                            LicenceEntryCard(entry = entry)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LicenceEntryCard(entry: OpenSourceLicenceEntry) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AboutCardBg)
            .border(1.dp, AboutNeutralBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = entry.artifacts,
                color = AboutNeutralDim,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = entry.licence,
            color = AboutCyan400,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun AboutSectionHeader(
    icon: ImageVector,
    title: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = AboutCyan400,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title.uppercase(),
            color = AboutCyan400,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
    }
}

@Composable
private fun AboutLinkRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = AboutNeutralMuted,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                color = Color.White,
                fontSize = 13.sp
            )
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = AboutNeutralDim,
            modifier = Modifier.size(18.dp)
        )
    }
}
