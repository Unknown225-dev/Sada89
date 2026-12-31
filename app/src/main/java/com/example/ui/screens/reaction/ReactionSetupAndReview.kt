package com.example.ui.screens.reaction

import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.reaction.ExportResolution
import com.example.reaction.PipShape
import com.example.reaction.ReactionAspectRatio
import com.example.reaction.ReactionCaptureMode
import com.example.reaction.ReactionLayout
import com.example.reaction.ReactionUiState
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.SadaTheme
import com.example.util.FormatUtils

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReactionSetupView(
    state: ReactionUiState,
    onPickVideo: () -> Unit,
    onSelectLayout: (ReactionLayout) -> Unit,
    onSelectAspectRatio: (ReactionAspectRatio) -> Unit,
    onSelectPipShape: (PipShape) -> Unit,
    onSelectCaptureMode: (ReactionCaptureMode) -> Unit,
    onSelectResolution: (ExportResolution) -> Unit,
    onOpenStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(
                        text = stringResource(R.string.reaction_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.reaction_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Reference Video Picker Card (SAF OpenDocument)
            item {
                val hasVideo = state.referenceVideoUri != null
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = if (hasVideo) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        width = if (hasVideo) 1.5.dp else 1.dp,
                        color = if (hasVideo) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(onClick = onPickVideo)
                        .testTag("reaction_pick_video_card")
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (hasVideo) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        ) {
                            Icon(
                                imageVector = if (hasVideo) Icons.Rounded.Movie else Icons.Rounded.VideoLibrary,
                                contentDescription = null,
                                tint = if (hasVideo) Color.White else MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(14.dp)
                                    .size(28.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (hasVideo) {
                                    state.referenceFileName.ifBlank { stringResource(R.string.reaction_selected_video) }
                                } else {
                                    stringResource(R.string.reaction_pick_video)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = when {
                                    hasVideo && state.referenceDurationMs > 0L && state.referenceWidth > 0 && state.referenceHeight > 0 ->
                                        stringResource(
                                            R.string.reaction_video_meta_note,
                                            FormatUtils.formatDurationShort(state.referenceDurationMs),
                                            state.referenceWidth,
                                            state.referenceHeight
                                        )
                                    hasVideo && state.referenceDurationMs > 0L ->
                                        stringResource(
                                            R.string.reaction_video_duration_note,
                                            FormatUtils.formatDurationShort(state.referenceDurationMs)
                                        )
                                    else ->
                                        stringResource(
                                            R.string.reaction_max_duration_cap,
                                            FormatUtils.formatDurationShort(state.maxDurationMs)
                                        )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (hasVideo) {
                            Text(
                                text = stringResource(R.string.reaction_change_video),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Capture Mode (Video+Audio vs Audio-Only)
            item {
                SetupSectionCard(title = stringResource(R.string.reaction_capture_mode_title)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ModeOptionTile(
                            icon = Icons.Rounded.Videocam,
                            title = stringResource(R.string.reaction_mode_video_audio),
                            selected = state.captureMode == ReactionCaptureMode.VIDEO_AND_AUDIO,
                            testTag = "reaction_mode_video_audio",
                            onClick = { onSelectCaptureMode(ReactionCaptureMode.VIDEO_AND_AUDIO) },
                            modifier = Modifier.weight(1f)
                        )
                        ModeOptionTile(
                            icon = Icons.Rounded.Mic,
                            title = stringResource(R.string.reaction_mode_audio_only),
                            selected = state.captureMode == ReactionCaptureMode.AUDIO_ONLY,
                            testTag = "reaction_mode_audio_only",
                            onClick = { onSelectCaptureMode(ReactionCaptureMode.AUDIO_ONLY) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Layout Selector (only relevant for Video + Audio)
            if (state.captureMode == ReactionCaptureMode.VIDEO_AND_AUDIO) {
                item {
                    SetupSectionCard(title = stringResource(R.string.reaction_layout_title)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LayoutDiagramCard(
                                layout = ReactionLayout.SPLIT_VERTICAL,
                                title = stringResource(R.string.reaction_layout_split),
                                subtitle = stringResource(R.string.reaction_layout_split_desc),
                                selected = state.layout == ReactionLayout.SPLIT_VERTICAL,
                                onClick = { onSelectLayout(ReactionLayout.SPLIT_VERTICAL) },
                                modifier = Modifier.weight(1f)
                            )
                            LayoutDiagramCard(
                                layout = ReactionLayout.PIP,
                                title = stringResource(R.string.reaction_layout_pip),
                                subtitle = stringResource(R.string.reaction_layout_pip_desc),
                                selected = state.layout == ReactionLayout.PIP,
                                onClick = { onSelectLayout(ReactionLayout.PIP) },
                                modifier = Modifier.weight(1f)
                            )
                            LayoutDiagramCard(
                                layout = ReactionLayout.SIDE_BY_SIDE,
                                title = stringResource(R.string.reaction_layout_side),
                                subtitle = stringResource(R.string.reaction_layout_side_desc),
                                selected = state.layout == ReactionLayout.SIDE_BY_SIDE,
                                onClick = { onSelectLayout(ReactionLayout.SIDE_BY_SIDE) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (state.layout == ReactionLayout.PIP) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.reaction_pip_shape_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = state.pipShape == PipShape.CIRCLE,
                                    onClick = { onSelectPipShape(PipShape.CIRCLE) },
                                    label = { Text(stringResource(R.string.reaction_pip_circle)) }
                                )
                                FilterChip(
                                    selected = state.pipShape == PipShape.ROUNDED_SQUARE,
                                    onClick = { onSelectPipShape(PipShape.ROUNDED_SQUARE) },
                                    label = { Text(stringResource(R.string.reaction_pip_rounded)) }
                                )
                            }
                        }
                    }
                }
            }

            // Aspect Ratio Selector (Auto match reference video, 9:16, 16:9, 1:1, 4:5)
            item {
                val (outW, outH) = state.resolvedOutputSize
                SetupSectionCard(title = stringResource(R.string.reaction_aspect_title)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val ratioItems = listOf(
                            ReactionAspectRatio.AUTO to R.string.reaction_aspect_auto,
                            ReactionAspectRatio.RATIO_9_16 to R.string.reaction_aspect_9_16,
                            ReactionAspectRatio.RATIO_16_9 to R.string.reaction_aspect_16_9,
                            ReactionAspectRatio.RATIO_1_1 to R.string.reaction_aspect_1_1,
                            ReactionAspectRatio.RATIO_4_5 to R.string.reaction_aspect_4_5
                        )
                        ratioItems.forEach { (ratio, labelRes) ->
                            val selected = state.aspectRatio == ratio
                            val previewRatio = ratio.resolveFloatRatio(
                                state.referenceWidth,
                                state.referenceHeight
                            )
                            val (boxW, boxH) = when {
                                previewRatio > 1.2f -> 20.dp to 12.dp
                                previewRatio < 0.75f -> 11.dp to 18.dp
                                previewRatio < 0.95f -> 13.dp to 16.dp
                                else -> 15.dp to 15.dp
                            }
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectAspectRatio(ratio) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(width = boxW, height = boxH)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(
                                                if (selected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                                }
                                            )
                                    )
                                },
                                label = { Text(stringResource(labelRes)) },
                                modifier = Modifier.testTag("reaction_aspect_${ratio.name.lowercase()}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = "${state.resolution.label} · ${
                                stringResource(R.string.reaction_output_size_badge, outW, outH)
                            }",
                            style = MonoBadgeTextStyle,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Export Resolution
            item {
                SetupSectionCard(title = stringResource(R.string.reaction_resolution_title)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = state.resolution == ExportResolution.HD_720P,
                            onClick = { onSelectResolution(ExportResolution.HD_720P) },
                            label = { Text(stringResource(R.string.reaction_res_720p)) }
                        )
                        FilterChip(
                            selected = state.resolution == ExportResolution.FHD_1080P,
                            onClick = { onSelectResolution(ExportResolution.FHD_1080P) },
                            label = { Text(stringResource(R.string.reaction_res_1080p)) }
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(
                            R.string.reaction_max_duration_cap,
                            FormatUtils.formatDurationShort(state.maxDurationMs)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Button(
                    onClick = onOpenStudio,
                    enabled = state.referenceVideoUri != null,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("reaction_open_studio_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VideoCall,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.reaction_start_studio),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}

@Composable
fun ReactionMergingView(
    progress: Float,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pct = (progress * 100f).toInt().coerceIn(0, 100)
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = { progress.coerceIn(0.03f, 1f) },
                strokeWidth = 8.dp,
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.size(116.dp)
            )
            Text(
                text = "$pct%",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.reaction_merging_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.reaction_merging_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        LinearProgressIndicator(
            progress = { progress.coerceIn(0.02f, 1f) },
            strokeCap = StrokeCap.Round,
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
        )
        Spacer(modifier = Modifier.height(28.dp))
        OutlinedButton(
            onClick = onCancel,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.testTag("reaction_cancel_merge_button")
        ) {
            Text(stringResource(R.string.reaction_cancel_merge))
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun ReactionReviewView(
    state: ReactionUiState,
    onUpdateTrimRange: (Long, Long) -> Unit,
    onApplyTrim: () -> Unit,
    onSaveToMovies: () -> Unit,
    onShare: () -> Unit,
    onNewReaction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val file = state.exportedVideoFile
    val activityContext = SadaTheme.localeInfo.activityContext

    val exoPlayer = remember(file?.absolutePath) {
        ExoPlayer.Builder(activityContext).build().apply {
            if (file != null) {
                setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
                repeatMode = Player.REPEAT_MODE_ALL
                prepare()
                playWhenReady = true
            }
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
    }

    val totalMs = state.exportedDurationMs.coerceAtLeast(1000L)
    val sliderStart = (state.trimStartMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 0.95f)
    val sliderEnd = (state.trimEndMs.toFloat() / totalMs.toFloat()).coerceIn(sliderStart + 0.02f, 1f)
    val trimmedLengthMs = (state.trimEndMs - state.trimStartMs).coerceAtLeast(0L)
    val canApplyTrim = state.trimStartMs > 200L || state.trimEndMs < totalMs - 200L

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.reaction_review_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = if (state.exportedWidth > 0 && state.exportedHeight > 0) {
                                "${state.exportedWidth}×${state.exportedHeight}"
                            } else {
                                state.resolution.label
                            },
                            style = MonoBadgeTextStyle,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Video Preview Player sized to actual exported aspect ratio
            item {
                val previewAspect = state.exportedAspectRatio.coerceIn(0.5625f, 1.9f)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.Black,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(previewAspect)
                        .clip(RoundedCornerShape(22.dp))
                ) {
                    if (file != null) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    player = exoPlayer
                                    useController = true
                                }
                            },
                            update = { view -> view.player = exoPlayer },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Trim Start/End Controls
            item {
                SetupSectionCard(title = stringResource(R.string.reaction_trim_title)) {
                    Text(
                        text = stringResource(
                            R.string.reaction_trim_range,
                            FormatUtils.formatDurationShort(state.trimStartMs),
                            FormatUtils.formatDurationShort(state.trimEndMs),
                            FormatUtils.formatDurationShort(trimmedLengthMs)
                        ),
                        style = MonoBadgeTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    RangeSlider(
                        value = sliderStart..sliderEnd,
                        onValueChange = { range ->
                            val newStart = (range.start * totalMs).toLong()
                            val newEnd = (range.endInclusive * totalMs).toLong()
                            onUpdateTrimRange(newStart, newEnd)
                            exoPlayer.seekTo(newStart)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (canApplyTrim) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                exoPlayer.pause()
                                onApplyTrim()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCut,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.reaction_apply_trim))
                        }
                    }
                }
            }

            // Save & Share Actions
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onSaveToMovies,
                        enabled = state.savedGalleryUri == null,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("reaction_save_movies_button")
                    ) {
                        Icon(
                            imageVector = if (state.savedGalleryUri != null) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.Download
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (state.savedGalleryUri != null) {
                                stringResource(R.string.reaction_saved_movies)
                            } else {
                                stringResource(R.string.reaction_save_gallery)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onShare,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("reaction_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.reaction_share_video))
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onNewReaction,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.reaction_new_session))
                }
            }
        }
    }
}

@Composable
private fun SetupSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun ModeOptionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LayoutDiagramCard(
    layout: ReactionLayout,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    val secondaryBlock = if (selected) {
        SadaTheme.extendedColors.playbackWave
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Visual mini-frame diagram
            Box(
                modifier = Modifier
                    .width(46.dp)
                    .height(62.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(3.dp)
            ) {
                when (layout) {
                    ReactionLayout.SPLIT_VERTICAL -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(accent.copy(alpha = 0.7f))
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(secondaryBlock)
                            )
                        }
                    }
                    ReactionLayout.SIDE_BY_SIDE -> {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(accent.copy(alpha = 0.7f))
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(secondaryBlock)
                            )
                        }
                    }
                    ReactionLayout.PIP -> {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(accent.copy(alpha = 0.55f))
                            )
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .align(Alignment.TopEnd)
                                    .padding(2.dp)
                                    .clip(CircleShape)
                                    .background(secondaryBlock)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}
