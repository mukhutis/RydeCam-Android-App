package com.rydecam.app.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.rydecam.app.database.RecordingEntity
import com.rydecam.app.settings.UserPreferences
import com.rydecam.app.storage.StorageQuotaManager
import com.rydecam.app.ui.theme.AccentAmber
import com.rydecam.app.ui.theme.RydeCamBlack
import com.rydecam.app.ui.theme.RydeCamSurface
import com.rydecam.app.ui.theme.HudCyan
import com.rydecam.app.ui.theme.RecRed
import com.rydecam.app.ui.theme.SpeedometerGreen
import com.rydecam.app.ui.theme.TextMuted
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(onNavigateBack: () -> Unit) {
    val app = RydeCamApplication.instance
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val allRecordings by app.database.recordingDao().getAllRecordingsFlow().collectAsState(initial = emptyList())
    val normalRecordings by app.database.recordingDao().getNormalRecordingsFlow().collectAsState(initial = emptyList())
    val protectedRecordings by app.database.recordingDao().getProtectedRecordingsFlow().collectAsState(initial = emptyList())
    val activeBurnInIds by app.videoGpsBurnInProcessor.activeBurnInRecordingIds.collectAsState()
    val prefs by app.preferencesRepository.userPreferencesFlow.collectAsState(initial = UserPreferences())

    var deleteCandidate by remember { mutableStateOf<RecordingEntity?>(null) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        stringResource(R.string.library_title),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = RydeCamBlack,
                    titleContentColor = Color.White
                )
            )
        },
        containerColor = RydeCamBlack
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = RydeCamBlack,
                contentColor = Color.White,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                        color = when (selectedTabIndex) {
                            2 -> AccentAmber
                            else -> HudCyan
                        }
                    )
                }
            ) {
                Tab(
                    selected = selectedTabIndex == 0,
                    onClick = { selectedTabIndex = 0 },
                    text = { Text(stringResource(R.string.library_tab_all, allRecordings.size)) }
                )
                Tab(
                    selected = selectedTabIndex == 1,
                    onClick = { selectedTabIndex = 1 },
                    text = { Text(stringResource(R.string.library_tab_normal, normalRecordings.size)) }
                )
                Tab(
                    selected = selectedTabIndex == 2,
                    onClick = { selectedTabIndex = 2 },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Lock, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.library_tab_incidents, protectedRecordings.size), color = AccentAmber)
                        }
                    }
                )
            }

            val list = when (selectedTabIndex) {
                1 -> normalRecordings
                2 -> protectedRecordings
                else -> allRecordings
            }

            if (list.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(
                                when (selectedTabIndex) {
                                    1 -> R.string.library_empty_normal_title
                                    2 -> R.string.library_empty_incidents_title
                                    else -> R.string.library_empty_all_title
                                }
                            ),
                            color = TextMuted,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(
                                when (selectedTabIndex) {
                                    1 -> R.string.library_empty_normal_subtitle
                                    2 -> R.string.library_empty_incidents_subtitle
                                    else -> R.string.library_empty_all_subtitle
                                }
                            ),
                            color = TextMuted.copy(alpha = 0.6f),
                            fontSize = 12.sp
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(list, key = { it.id }) { recording ->
                        RecordingCard(
                            recording = recording,
                            isIncidentFolder = recording.isProtected || app.storageQuotaManager.isIncidentFolderPath(recording.filePath),
                            isEmbeddingGps = recording.id in activeBurnInIds,
                            speedUnit = prefs.speedUnit,
                            onPlay = {
                                openRecordingInDefaultPlayer(context, recording, app.storageQuotaManager)
                            },
                            onToggleProtection = {
                                scope.launch {
                                    app.storageQuotaManager.moveRecordingProtectionState(
                                        recording = recording,
                                        protect = !recording.isProtected
                                    )
                                }
                            },
                            onDelete = {
                                deleteCandidate = recording
                            },
                            onShare = {
                                shareRecording(context, recording, app.storageQuotaManager)
                            }
                        )
                    }
                }
            }
        }

        deleteCandidate?.let { recording ->
            AlertDialog(
                onDismissRequest = { deleteCandidate = null },
                title = {
                    Text(
                        stringResource(
                            if (recording.isProtected) R.string.library_delete_protected_title
                            else R.string.library_delete_normal_title
                        )
                    )
                },
                text = {
                    Text(
                        stringResource(
                            if (recording.isProtected) R.string.library_delete_protected_message
                            else R.string.library_delete_normal_message
                        )
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            scope.launch {
                                app.storageQuotaManager.deleteRecordingFileAndRecord(recording)
                                app.storageQuotaManager.refreshStats()
                                deleteCandidate = null
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RecRed)
                    ) {
                        Text(stringResource(R.string.library_delete_confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deleteCandidate = null }) {
                        Text(stringResource(R.string.common_cancel))
                    }
                }
            )
        }
    }
}

private fun openRecordingInDefaultPlayer(
    context: Context,
    recording: RecordingEntity,
    storageQuotaManager: StorageQuotaManager
) {
    val file = File(recording.filePath)
    if (!file.exists()) {
        Toast.makeText(context, context.getString(R.string.library_toast_file_not_found), Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val uri = storageQuotaManager.getPlayableUri(file)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(recording.fileName, uri)
        }
        context.startActivity(viewIntent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, context.getString(R.string.library_toast_no_player), Toast.LENGTH_SHORT).show()
    } catch (_: Exception) {
        Toast.makeText(context, context.getString(R.string.library_toast_open_error), Toast.LENGTH_SHORT).show()
    }
}

private fun shareRecording(
    context: Context,
    recording: RecordingEntity,
    storageQuotaManager: StorageQuotaManager
) {
    val file = File(recording.filePath)
    if (!file.exists()) {
        Toast.makeText(context, context.getString(R.string.library_toast_file_not_found), Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val uri = storageQuotaManager.getPlayableUri(file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(recording.fileName, uri)
        }
        context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.library_share_chooser_title)))
    } catch (_: Exception) {
        Toast.makeText(context, context.getString(R.string.library_toast_share_error), Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun RecordingCard(
    recording: RecordingEntity,
    isIncidentFolder: Boolean,
    isEmbeddingGps: Boolean = false,
    speedUnit: String = "KMH",
    onPlay: () -> Unit,
    onToggleProtection: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }
    val dateStr = remember(recording.startTimeMillis) { dateFormat.format(Date(recording.startTimeMillis)) }
    val sizeMb = recording.fileSizeBytes.toDouble() / (1024 * 1024)
    val is4k = recording.resolution.contains("4K", ignoreCase = true)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = RydeCamSurface),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onPlay)
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isIncidentFolder) Icons.Default.Lock else Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.library_play_video_desc),
                        tint = if (isIncidentFolder) AccentAmber else HudCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = recording.fileName,
                        color = HudCyan,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        textDecoration = TextDecoration.Underline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (is4k) AccentAmber.copy(alpha = 0.2f) else HudCyan.copy(alpha = 0.2f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = recording.resolution,
                        color = if (is4k) AccentAmber else HudCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (isIncidentFolder) AccentAmber.copy(alpha = 0.16f) else HudCyan.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = if (isIncidentFolder) Icons.Default.Lock else Icons.Default.Folder,
                            contentDescription = null,
                            tint = if (isIncidentFolder) AccentAmber else HudCyan,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isIncidentFolder) {
                                "${StorageQuotaManager.RYDECAM_ROOT_DIR}/${StorageQuotaManager.INCIDENTS_SUBDIR}"
                            } else {
                                "${StorageQuotaManager.RYDECAM_ROOT_DIR}/${StorageQuotaManager.NORMAL_SUBDIR}"
                            },
                            color = if (isIncidentFolder) AccentAmber else HudCyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (isEmbeddingGps) {
                        Text(
                            text = stringResource(R.string.library_embedding_gps),
                            color = AccentAmber,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = dateStr, color = TextMuted, fontSize = 12.sp)
                Text(
                    text = stringResource(R.string.library_card_meta, recording.durationSeconds, sizeMb),
                    color = TextMuted,
                    fontSize = 12.sp
                )
            }

            if (recording.maxSpeedKmh != null && recording.maxSpeedKmh > 0) {
                val isMph = speedUnit.equals("MPH", ignoreCase = true) || speedUnit.equals("M/HR", ignoreCase = true)
                val speedFactor = if (isMph) 0.621371 else 1.0
                val speedUnitLabel = stringResource(if (isMph) R.string.unit_mph else R.string.unit_kmh)
                val avgSpeedDisplay = (recording.averageSpeedKmh ?: 0.0) * speedFactor
                val maxSpeedDisplay = recording.maxSpeedKmh * speedFactor
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.library_card_speed, avgSpeedDisplay, maxSpeedDisplay, speedUnitLabel),
                    color = SpeedometerGreen,
                    fontSize = 11.sp
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPlay) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.library_action_play_desc),
                        tint = HudCyan
                    )
                }
                IconButton(onClick = onToggleProtection) {
                    Icon(
                        imageVector = if (recording.isProtected) Icons.Default.LockOpen else Icons.Default.Lock,
                        contentDescription = stringResource(
                            if (recording.isProtected) R.string.library_action_move_normal_desc
                            else R.string.library_action_lock_incident_desc
                        ),
                        tint = if (recording.isProtected) AccentAmber else TextMuted
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = stringResource(R.string.common_share),
                        tint = HudCyan
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.common_delete),
                        tint = RecRed
                    )
                }
            }
        }
    }
}
