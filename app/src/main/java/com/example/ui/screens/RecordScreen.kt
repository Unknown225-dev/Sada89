package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.FolderEntity
import com.example.data.model.AudioChannelMode
import com.example.data.model.LiveRecordingState
import com.example.data.model.RecordingPhase
import com.example.data.model.RecordingSettings
import com.example.data.model.StorageInfo
import com.example.data.model.StorageWarningLevel
import com.example.ui.components.LiveWaveformCanvas
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.SadaTheme
import com.example.ui.theme.TimerTextStyle
import com.example.util.FormatUtils

@Composable
fun RecordScreen(
    liveState: LiveRecordingState,
    settings: RecordingSettings,
    storageInfo: StorageInfo,
    folders: List<FolderEntity>,
    onStartRecording: () -> Unit,
    onPauseRecording: () -> Unit,
    onResumeRecording: () -> Unit,
    onStopAndSave: () -> Unit,
    onDiscard: () -> Unit,
    onAddBookmark: (String) -> Unit,
    onSelectFolder: (Long?) -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activityContext = SadaTheme.localeInfo.activityContext
    val haptics = LocalHapticFeedback.current
    val isRecording = liveState.phase is RecordingPhase.Recording
    val isPaused = liveState.phase is RecordingPhase.Paused
    val isActiveSession = isRecording || isPaused
    val isSaving = liveState.phase is RecordingPhase.Saving

    var showMicRationale by remember { mutableStateOf(false) }
    var showPermissionDeniedDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showFolderMenu by remember { mutableStateOf(false) }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onStartRecording()
    }

    val startWithNotificationCheck = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                onStartRecording()
            } else {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            onStartRecording()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startWithNotificationCheck()
        } else {
            showPermissionDeniedDialog = true
        }
    }

    val requestMicAndStart = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startWithNotificationCheck()
        } else {
            showMicRationale = true
        }
    }

    val statusText = when (liveState.phase) {
        is RecordingPhase.Idle -> stringResource(R.string.record_ready)
        is RecordingPhase.Recording -> stringResource(R.string.record_active)
        is RecordingPhase.Paused -> stringResource(R.string.record_paused)
        is RecordingPhase.Saving -> stringResource(R.string.record_saving)
        is RecordingPhase.Error -> stringResource(
            R.string.record_error_prefix,
            liveState.phase.message
        )
    }

    val statusAccent by animateColorAsState(
        targetValue = when (liveState.phase) {
            is RecordingPhase.Recording -> SadaTheme.extendedColors.recordActive
            is RecordingPhase.Paused -> SadaTheme.extendedColors.recordPaused
            is RecordingPhase.Error -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "status_accent"
    )

    val channelLabel = if (settings.channelMode == AudioChannelMode.STEREO) {
        stringResource(R.string.record_stereo)
    } else {
        stringResource(R.string.record_mono)
    }
    val formatChipText = stringResource(
        R.string.record_format_chip,
        (if (isActiveSession) liveState.activeFormat else settings.format).shortLabel,
        FormatUtils.formatSampleRateKhz(settings.sampleRate),
        channelLabel
    )

    val selectedFolderName = folders.firstOrNull { it.id == liveState.selectedFolderId }?.name
        ?: stringResource(R.string.library_folder_default)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    )
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: App title + live storage pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(20.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                // Remaining storage chip
                val storageColor = when (storageInfo.warningLevel) {
                    StorageWarningLevel.CRITICAL -> MaterialTheme.colorScheme.error
                    StorageWarningLevel.LOW -> SadaTheme.extendedColors.recordPaused
                    StorageWarningLevel.NORMAL -> SadaTheme.extendedColors.playbackWave
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = storageColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(
                                R.string.record_storage_remaining,
                                FormatUtils.formatBytes(storageInfo.availableBytes)
                            ),
                            style = MonoBadgeTextStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Format & Target folder compact bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = formatChipText,
                        style = MonoBadgeTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }

                if (folders.isNotEmpty() && !isActiveSession) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { showFolderMenu = true }
                                .testTag("record_folder_selector")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = stringResource(R.string.record_folder_picker),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = selectedFolderName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showFolderMenu,
                            onDismissRequest = { showFolderMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.library_folder_default)) },
                                onClick = {
                                    onSelectFolder(null)
                                    showFolderMenu = false
                                }
                            )
                            folders.forEach { folder ->
                                DropdownMenuItem(
                                    text = { Text(folder.name) },
                                    onClick = {
                                        onSelectFolder(folder.id)
                                        showFolderMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Storage warning banner if low or critical
            if (storageInfo.warningLevel != StorageWarningLevel.NORMAL) {
                Spacer(modifier = Modifier.height(12.dp))
                val isCritical = storageInfo.warningLevel == StorageWarningLevel.CRITICAL
                val bannerColor = if (isCritical) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                } else {
                    SadaTheme.extendedColors.recordPaused.copy(alpha = 0.14f)
                }
                val contentColor = if (isCritical) {
                    MaterialTheme.colorScheme.error
                } else {
                    SadaTheme.extendedColors.recordPaused
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = bannerColor,
                    border = BorderStroke(1.dp, contentColor.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isCritical) {
                                stringResource(
                                    R.string.record_storage_critical_warning,
                                    FormatUtils.formatBytes(storageInfo.availableBytes)
                                )
                            } else {
                                stringResource(
                                    R.string.record_storage_low_warning,
                                    FormatUtils.formatBytes(storageInfo.availableBytes)
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(0.55f))

            // Status pill
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, statusAccent.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusAccent)
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelLarge,
                        color = statusAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Precision Tabular Timer (MM:SS.ms)
            Text(
                text = FormatUtils.formatDurationWithMs(liveState.elapsedMs),
                style = TimerTextStyle,
                color = when {
                    isRecording -> MaterialTheme.colorScheme.onBackground
                    isPaused -> SadaTheme.extendedColors.recordPaused
                    else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f)
                },
                modifier = Modifier.testTag("recording_timer_text")
            )

            if (isActiveSession && liveState.activeTitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${liveState.activeTitle}.${liveState.activeFormat.extension}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Real-time 60fps Waveform Stage
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(184.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LiveWaveformCanvas(
                        peaks = liveState.liveWaveform,
                        isRecording = isRecording,
                        isPaused = isPaused,
                        currentAmplitude = liveState.currentAmplitude,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Live markers strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = liveState.markers.isNotEmpty(),
                    enter = fadeIn() + scaleIn(initialScale = 0.9f),
                    exit = fadeOut()
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(liveState.markers) { marker ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                border = BorderStroke(
                                    1.dp,
                                    SadaTheme.extendedColors.recordPaused.copy(alpha = 0.4f)
                                )
                            ) {
                                Text(
                                    text = "◆ ${FormatUtils.formatDurationShort(marker.timestampMs)}",
                                    style = MonoBadgeTextStyle,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(0.65f))

            // Primary Control Deck: [Discard]   (RECORD/STOP)   [Pause/Resume]
            // Plus Marker pill cleanly positioned above or alongside
            AnimatedVisibility(
                visible = isActiveSession,
                enter = fadeIn() + scaleIn(initialScale = 0.85f),
                exit = fadeOut() + scaleOut(targetScale = 0.85f)
            ) {
                val bookmarkPrefix = stringResource(R.string.record_bookmark)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .padding(bottom = 18.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable {
                            if (settings.hapticsEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onAddBookmark(bookmarkPrefix)
                        }
                        .testTag("add_bookmark_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkAdd,
                            contentDescription = null,
                            tint = SadaTheme.extendedColors.recordPaused,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.record_bookmark),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (liveState.markers.isNotEmpty()) {
                            Surface(
                                shape = CircleShape,
                                color = SadaTheme.extendedColors.recordPaused.copy(alpha = 0.22f)
                            ) {
                                Text(
                                    text = liveState.markers.size.toString(),
                                    style = MonoBadgeTextStyle,
                                    color = SadaTheme.extendedColors.recordPaused,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Discard button slot
                Box(
                    modifier = Modifier.size(64.dp),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isActiveSession,
                        enter = fadeIn() + scaleIn(),
                        exit = fadeOut() + scaleOut()
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            IconButton(
                                onClick = {
                                    if (settings.hapticsEnabled) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    showDiscardDialog = true
                                },
                                modifier = Modifier
                                    .size(56.dp)
                                    .testTag("discard_recording_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.record_discard),
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }

                // Giant Center Record / Stop Button with live amplitude ring
                RecordShutterButton(
                    isRecording = isRecording,
                    isPaused = isPaused,
                    isSaving = isSaving,
                    amplitude = liveState.currentAmplitude,
                    onClick = {
                        if (settings.hapticsEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        if (isActiveSession) {
                            onStopAndSave()
                        } else {
                            requestMicAndStart()
                        }
                    }
                )

                // Pause / Resume button slot
                Box(
                    modifier = Modifier.size(64.dp),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isActiveSession,
                        enter = fadeIn() + scaleIn(),
                        exit = fadeOut() + scaleOut()
                    ) {
                        val pauseBg = if (isPaused) {
                            SadaTheme.extendedColors.recordPaused
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                        val pauseTint = if (isPaused) {
                            MaterialTheme.colorScheme.onTertiary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                        Surface(
                            shape = CircleShape,
                            color = pauseBg,
                            border = BorderStroke(
                                1.dp,
                                if (isPaused) Color.Transparent else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            IconButton(
                                onClick = {
                                    if (settings.hapticsEnabled) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    if (isPaused) onResumeRecording() else onPauseRecording()
                                },
                                modifier = Modifier
                                    .size(56.dp)
                                    .testTag("pause_resume_button")
                            ) {
                                Icon(
                                    imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = stringResource(
                                        if (isPaused) R.string.record_resume else R.string.record_pause
                                    ),
                                    tint = pauseTint,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Microphone Permission Rationale Dialog
    if (showMicRationale) {
        AlertDialog(
            onDismissRequest = { showMicRationale = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(stringResource(R.string.perm_mic_title)) },
            text = { Text(stringResource(R.string.perm_mic_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showMicRationale = false
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier.testTag("perm_mic_allow_button")
                ) {
                    Text(stringResource(R.string.perm_mic_grant))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMicRationale = false }) {
                    Text(stringResource(R.string.perm_mic_not_now))
                }
            }
        )
    }

    // Microphone Denied Settings Dialog
    if (showPermissionDeniedDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDeniedDialog = false },
            title = { Text(stringResource(R.string.perm_mic_title)) },
            text = { Text(stringResource(R.string.perm_mic_denied_hint)) },
            confirmButton = {
                Button(
                    onClick = {
                        showPermissionDeniedDialog = false
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        activityContext.startActivity(intent)
                    }
                ) {
                    Text(stringResource(R.string.perm_open_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionDeniedDialog = false }) {
                    Text(stringResource(R.string.library_close))
                }
            }
        )
    }

    // Discard Confirmation Dialog
    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(stringResource(R.string.record_discard_title)) },
            text = { Text(stringResource(R.string.record_discard_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardDialog = false
                        onDiscard()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_discard_button")
                ) {
                    Text(stringResource(R.string.record_discard_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text(stringResource(R.string.record_keep))
                }
            }
        )
    }

    // Clear Error Dialog if engine hit an error
    if (liveState.phase is RecordingPhase.Error) {
        AlertDialog(
            onDismissRequest = onClearError,
            title = { Text(stringResource(R.string.app_name)) },
            text = {
                Text(stringResource(R.string.record_error_prefix, liveState.phase.message))
            },
            confirmButton = {
                TextButton(onClick = onClearError) {
                    Text(stringResource(R.string.library_close))
                }
            }
        )
    }
}

@Composable
private fun RecordShutterButton(
    isRecording: Boolean,
    isPaused: Boolean,
    isSaving: Boolean,
    amplitude: Float,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "shutter_scale"
    )
    val outerRingScale by animateFloatAsState(
        targetValue = when {
            isRecording -> 1.06f + amplitude * 0.24f
            isPaused -> 1.03f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow),
        label = "outer_ring_scale"
    )
    val innerCorner by animateDpAsState(
        targetValue = if (isRecording || isPaused) 10.dp else 28.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "inner_corner"
    )
    val innerSize by animateDpAsState(
        targetValue = if (isRecording || isPaused) 30.dp else 56.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "inner_size"
    )
    val accent = if (isPaused) {
        SadaTheme.extendedColors.recordPaused
    } else {
        SadaTheme.extendedColors.recordActive
    }
    val cd = if (isRecording || isPaused) {
        stringResource(R.string.record_stop_cd)
    } else {
        stringResource(R.string.record_start_cd)
    }

    Box(
        modifier = Modifier.size(116.dp),
        contentAlignment = Alignment.Center
    ) {
        // Live breathing amplitude halo
        Box(
            modifier = Modifier
                .size(102.dp)
                .scale(outerRingScale)
                .clip(CircleShape)
                .background(
                    if (isRecording || isPaused) {
                        accent.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                    }
                )
        )

        // Outer metallic shutter bezel
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(
                width = 3.dp,
                color = if (isRecording || isPaused) accent else MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .size(88.dp)
                .scale(pressScale)
                .clip(CircleShape)
                .clickable(
                    enabled = !isSaving,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
                .semantics { contentDescription = cd }
                .testTag("record_shutter_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(32.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(innerSize)
                            .clip(RoundedCornerShape(innerCorner))
                            .background(accent),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!isRecording && !isPaused) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
