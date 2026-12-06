package com.rydecam.app.ui.dialogs

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rydecam.app.RydeCamApplication
import com.rydecam.app.navigation.NavigationCompanionManager
import com.rydecam.app.settings.UserPreferences
import com.rydecam.app.ui.theme.AccentAmber
import com.rydecam.app.ui.theme.HudCyan
import com.rydecam.app.ui.theme.RydeCamSurface
import com.rydecam.app.ui.theme.RydeCamSurfaceElevated
import com.rydecam.app.ui.theme.SpeedometerGreen
import com.rydecam.app.ui.theme.TextMuted
import kotlinx.coroutines.launch

@Composable
fun SplitScreenGuideDialog(
    context: Context,
    launchedNavPackages: Set<String> = emptySet(),
    activeSplitNavPackage: String? = null,
    onActivateSplitNav: (String) -> Unit = {},
    onExitSplitNav: () -> Unit = {},
    onExternalNavLaunched: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val app = RydeCamApplication.instance
    val prefs by app.preferencesRepository.userPreferencesFlow.collectAsState(initial = UserPreferences())
    val scope = rememberCoroutineScope()
    val navManager = remember(context) { NavigationCompanionManager(context) }
    val installedApps = remember { navManager.getInstalledNavigationApps() }

    val config = LocalConfiguration.current
    val screenHeightDp = config.screenHeightDp
    val screenWidthDp = config.screenWidthDp
    val maxDialogHeight = (screenHeightDp * 0.86f).dp
    val minScrollWidth = maxOf(420.dp, (screenWidthDp * 0.94f).dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = maxDialogHeight),
            colors = CardDefaults.cardColors(containerColor = RydeCamSurfaceElevated),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {

                // Fixed Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(imageVector = Icons.Default.Map, contentDescription = null, tint = HudCyan, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("COMPANION NAVIGATION", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = TextMuted)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Bi-directionally Scrollable Body (Both Vertical & Horizontal)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                ) {
                    Column(modifier = Modifier.width(minScrollWidth)) {
                        Text(
                            text = "Select an app to open it in split-screen. Click again to exit split view into the background. Only one app stays in split-screen at a time.",
                            color = TextMuted,
                            fontSize = 12.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "SELECT COMPANION NAVIGATION APP",
                            color = HudCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(RydeCamSurface)
                        ) {
                            installedApps.forEachIndexed { index, appInfo ->
                                val isActiveInSplit = activeSplitNavPackage == appInfo.packageName
                                val isRunningInBackground = !isActiveInSplit && launchedNavPackages.contains(appInfo.packageName)
                                val isSelectedDefault = prefs.companionNavPackage == appInfo.packageName

                                val statusText = when {
                                    isActiveInSplit -> "Launched - click to exit split view"
                                    isRunningInBackground -> "Launched - running in background"
                                    appInfo.isInstalled -> "Installed - Ready to launch"
                                    else -> "Not installed - Ready to launch (in-app map)"
                                }
                                val statusColor = when {
                                    isActiveInSplit -> SpeedometerGreen
                                    isRunningInBackground -> AccentAmber
                                    appInfo.isInstalled -> TextMuted
                                    else -> TextMuted
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            when {
                                                isActiveInSplit -> Modifier
                                                    .background(SpeedometerGreen.copy(alpha = 0.14f))
                                                    .border(1.dp, SpeedometerGreen.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                                isRunningInBackground -> Modifier
                                                    .background(AccentAmber.copy(alpha = 0.08f))
                                                    .border(1.dp, AccentAmber.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                                isSelectedDefault -> Modifier
                                                    .background(HudCyan.copy(alpha = 0.08f))
                                                else -> Modifier
                                            }
                                        )
                                        .clickable {
                                            if (isActiveInSplit) {
                                                // Rule 2: Clicked in "Launched - click to exit split view" -> exit split view & move to background
                                                onExitSplitNav()
                                            } else {
                                                // Rules 1, 3 & 4: Open or restore in split view; previous split app automatically drops to background
                                                scope.launch {
                                                    app.preferencesRepository.updateCompanionNavPackage(appInfo.packageName)
                                                }
                                                onActivateSplitNav(appInfo.packageName)
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = appInfo.appName,
                                            color = if (isActiveInSplit) SpeedometerGreen else Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = statusText,
                                            color = statusColor,
                                            fontSize = 11.sp,
                                            fontWeight = if (isActiveInSplit || isRunningInBackground) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    if (isActiveInSplit) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Active in split view",
                                            tint = SpeedometerGreen,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                app.preferencesRepository.updateCompanionNavPackage(appInfo.packageName)
                                            }
                                            onActivateSplitNav(appInfo.packageName)
                                            onExternalNavLaunched()
                                            navManager.launchCompanionApp(appInfo.packageName)
                                            onDismiss()
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.OpenInNew,
                                            contentDescription = "Launch standalone app",
                                            tint = HudCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (index < installedApps.size - 1) {
                                    HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "SPLIT-SCREEN TOGGLE RULES",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "• Click any app above to launch it in split-screen view (status turns green: 'Launched - click to exit split view').\n• Click that app again to exit split-screen and keep it running in the background ('Launched - running in background').\n• Launching another app automatically moves the previous split-screen app to the background.\n• Tap HUD NAV anytime to toggle the active companion app between split-screen and background.",
                            color = TextMuted,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Fixed Footer Button
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = HudCyan),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (activeSplitNavPackage != null) "View Split Screen" else "Close",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
