package com.example.ui.screens.reaction

import android.annotation.SuppressLint
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.reaction.PipShape
import com.example.reaction.ReactionCaptureMode
import com.example.reaction.ReactionLayout
import com.example.reaction.ReactionUiState
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.SadaTheme
import com.example.util.FormatUtils
import java.io.File
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
fun ReactionStudioView(
    state: ReactionUiState,
    onBackToSetup: () -> Unit,
    onToggleCamera: () -> Unit,
    onToggleMicMute: () -> Unit,
    onSetReferenceVolume: (Float) -> Unit,
    onSetAutoDucking: (Boolean) -> Unit,
    onUpdatePipPosition: (Float, Float) -> Unit,
    onStartCountdownAndRecord: ((File) -> Unit) -> Unit,
    onPauseRecording: () -> Unit,
    onResumeRecording: () -> Unit,
    onStopAudioOnly: () -> Unit,
    onCameraVideoFinalized: (File) -> Unit,
    onCaptureError: (String) -> Unit,
    onMarkCameraStopped: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activityContext = SadaTheme.localeInfo.activityContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    val isVideoMode = state.captureMode == ReactionCaptureMode.VIDEO_AND_AUDIO
    val refUri = state.referenceVideoUri

    // Reference ExoPlayer synced with recording start/pause/resume
    val refPlayer = remember(refUri) {
        ExoPlayer.Builder(activityContext).build().apply {
            if (refUri != null) {
                setMediaItem(MediaItem.fromUri(refUri))
                repeatMode = Player.REPEAT_MODE_ONE
                prepare()
                playWhenReady = false
            }
        }
    }

    // Apply live reference volume + auto-ducking during active recording
    LaunchedEffect(state.referenceVolume, state.autoDucking, state.isRecording, refPlayer) {
        val duckFactor = if (state.isRecording && state.autoDucking) 0.45f else 1.0f
        refPlayer.volume = (state.referenceVolume * duckFactor).coerceIn(0f, 1f)
    }

    // Synchronize ExoPlayer playback with recording state
    LaunchedEffect(state.isRecording, state.isPaused, refPlayer) {
        if (state.isRecording && !state.isPaused) {
            refPlayer.play()
        } else {
            refPlayer.pause()
        }
    }

    // CameraX Preview & VideoCapture references
    val previewView = remember {
        PreviewView(activityContext).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var activeCameraRecording by remember { mutableStateOf<Recording?>(null) }

    // Apply live mute toggling to CameraX recording
    LaunchedEffect(state.isMicMuted, activeCameraRecording) {
        try {
            activeCameraRecording?.mute(state.isMicMuted)
        } catch (_: Exception) {
        }
    }

    // Auto-stop CameraX recording when max duration is reached
    LaunchedEffect(state.elapsedMs, state.isRecording) {
        if (state.isRecording && isVideoMode && state.elapsedMs >= state.maxDurationMs) {
            try {
                activeCameraRecording?.stop()
                activeCameraRecording = null
                onMarkCameraStopped()
            } catch (_: Exception) {
            }
        }
    }

    // Bind CameraX whenever lens changes (only in video mode)
    DisposableEffect(isVideoMode, state.isFrontCamera, lifecycleOwner) {
        if (!isVideoMode) {
            onDispose {}
        } else {
            val cameraProviderFuture = ProcessCameraProvider.getInstance(activityContext)
            var boundProvider: ProcessCameraProvider? = null
            val listener = Runnable {
                try {
                    val provider = cameraProviderFuture.get()
                    boundProvider = provider
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val qualitySelector = QualitySelector.from(
                        if (state.resolution.shortSide >= 1080) Quality.FHD else Quality.HD
                    )
                    val recorder = Recorder.Builder()
                        .setQualitySelector(qualitySelector)
                        .build()
                    val capture = VideoCapture.withOutput(recorder)
                    val selector = if (state.isFrontCamera) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                    videoCapture = capture
                } catch (e: Exception) {
                    onCaptureError(e.message ?: "Camera initialization failed")
                }
            }
            cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(activityContext))
            onDispose {
                try {
                    activeCameraRecording?.stop()
                    activeCameraRecording = null
                } catch (_: Exception) {
                }
                try {
                    boundProvider?.unbindAll()
                } catch (_: Exception) {
                }
            }
        }
    }

    DisposableEffect(refPlayer) {
        onDispose { refPlayer.release() }
    }

    @SuppressLint("MissingPermission")
    fun startCameraXRecording(targetFile: File) {
        val vc = videoCapture ?: run {
            onCaptureError("Camera not ready")
            return
        }
        val outputOptions = FileOutputOptions.Builder(targetFile).build()
        val recording = vc.output
            .prepareRecording(activityContext, outputOptions)
            .withAudioEnabled()
            .start(ContextCompat.getMainExecutor(activityContext)) { event ->
                when (event) {
                    is VideoRecordEvent.Finalize -> {
                        activeCameraRecording = null
                        if (!event.hasError()) {
                            onCameraVideoFinalized(targetFile)
                        } else {
                            onCaptureError("Recording error code ${event.error}")
                        }
                    }
                    else -> Unit
                }
            }
        recording.mute(state.isMicMuted)
        activeCameraRecording = recording
        refPlayer.seekTo(0L)
        refPlayer.play()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Stage area (letterboxed to exact selected/auto aspect ratio)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .aspectRatio(state.resolvedAspectRatio)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0E1216))
            ) {
            val stageW = constraints.maxWidth.toFloat()
            val stageH = constraints.maxHeight.toFloat()

            val referenceVideoView: @Composable (Modifier) -> Unit = { mod ->
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = refPlayer
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        }
                    },
                    update = { it.player = refPlayer },
                    modifier = mod.background(Color(0xFF0E1216))
                )
            }

            val cameraPreviewBlock: @Composable (Modifier) -> Unit = { mod ->
                AndroidView(
                    factory = { previewView },
                    modifier = mod.background(Color(0xFF1A1E24))
                )
            }

            if (!isVideoMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    referenceVideoView(Modifier.fillMaxSize())
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 18.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (state.isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = if (state.isMicMuted) MaterialTheme.colorScheme.error else SadaTheme.extendedColors.playbackWave,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.reaction_audio_only_badge),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }
                }
            } else {
                when (state.layout) {
                    ReactionLayout.SPLIT_VERTICAL -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            referenceVideoView(
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(Color.White.copy(alpha = 0.3f))
                            )
                            cameraPreviewBlock(
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                    }

                    ReactionLayout.SIDE_BY_SIDE -> {
                        Row(modifier = Modifier.fillMaxSize()) {
                            referenceVideoView(
                                Modifier
                                    .fillMaxHeight()
                                    .weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(2.dp)
                                    .background(Color.White.copy(alpha = 0.3f))
                            )
                            cameraPreviewBlock(
                                Modifier
                                    .fillMaxHeight()
                                    .weight(1f)
                            )
                        }
                    }

                    ReactionLayout.PIP -> {
                        Box(modifier = Modifier.fillMaxSize()) {
                            referenceVideoView(Modifier.fillMaxSize())

                            val bubbleDp = 128.dp
                            val bubblePx = with(density) { bubbleDp.toPx() }
                            val bubbleShape = if (state.pipShape == PipShape.CIRCLE) {
                                CircleShape
                            } else {
                                RoundedCornerShape(22.dp)
                            }
                            val centerX = state.pipNormalizedX * stageW
                            val centerY = state.pipNormalizedY * stageH

                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (centerX - bubblePx / 2f).roundToInt(),
                                            (centerY - bubblePx / 2f).roundToInt()
                                        )
                                    }
                                    .size(bubbleDp)
                                    .clip(bubbleShape)
                                    .border(2.5.dp, Color.White, bubbleShape)
                                    .pointerInput(stageW, stageH) {
                                        detectDragGestures { change, dragAmount ->
                                            change.consume()
                                            val newNx = ((state.pipNormalizedX * stageW + dragAmount.x) / stageW)
                                            val newNy = ((state.pipNormalizedY * stageH + dragAmount.y) / stageH)
                                            onUpdatePipPosition(newNx, newNy)
                                        }
                                    }
                            ) {
                                cameraPreviewBlock(Modifier.fillMaxSize())
                            }

                            if (!state.isRecording) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color.Black.copy(alpha = 0.55f),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 12.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.reaction_drag_hint),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Top overlay bar: Back + REC/PAUSED timer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f)
                ) {
                    IconButton(
                        onClick = {
                            if (state.isRecording) {
                                activeCameraRecording?.stop()
                                activeCameraRecording = null
                            }
                            onBackToSetup()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.reaction_back_setup),
                            tint = Color.White
                        )
                    }
                }

                if (state.isRecording) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.65f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (state.isPaused) {
                                            SadaTheme.extendedColors.recordPaused
                                        } else {
                                            SadaTheme.extendedColors.recordActive
                                        }
                                    )
                            )
                            Text(
                                text = "${
                                    FormatUtils.formatDurationShort(state.elapsedMs)
                                } / ${
                                    FormatUtils.formatDurationShort(state.maxDurationMs)
                                }",
                                style = MonoBadgeTextStyle,
                                color = Color.White
                            )
                        }
                    }
                }

                // Spacer to balance top row -> replaced with live aspect badge
                val (outW, outH) = state.resolvedOutputSize
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.58f)
                ) {
                    Text(
                        text = "${outW}×${outH}",
                        style = MonoBadgeTextStyle,
                        color = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // 3 - 2 - 1 Countdown Overlay
            androidx.compose.animation.AnimatedVisibility(
                visible = state.countdownValue != null,
                enter = fadeIn() + scaleIn(initialScale = 0.6f),
                exit = fadeOut() + scaleOut(targetScale = 1.3f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.72f),
                    border = BorderStroke(3.dp, SadaTheme.extendedColors.recordActive)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 42.dp, vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = state.countdownValue?.toString() ?: "",
                            fontSize = 68.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.reaction_countdown_hint),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
            }
        }

        // Bottom Studio Control Deck
        Surface(
            color = Color(0xFF0E1216),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Reference Audio Volume + Auto-Ducking Control
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = stringResource(R.string.reaction_ref_volume),
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp)
                    )
                    Slider(
                        value = state.referenceVolume,
                        onValueChange = onSetReferenceVolume,
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = state.autoDucking,
                        onClick = { onSetAutoDucking(!state.autoDucking) },
                        label = {
                            Text(
                                text = stringResource(R.string.reaction_ducking),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }

                // Action buttons row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Mic mute toggle
                    Surface(
                        shape = CircleShape,
                        color = if (state.isMicMuted) {
                            MaterialTheme.colorScheme.error
                        } else {
                            Color.White.copy(alpha = 0.14f)
                        }
                    ) {
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleMicMute()
                            },
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("reaction_mute_button")
                        ) {
                            Icon(
                                imageVector = if (state.isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = stringResource(
                                    if (state.isMicMuted) R.string.reaction_unmute_mic_cd else R.string.reaction_mute_mic_cd
                                ),
                                tint = Color.White
                            )
                        }
                    }

                    // Prominent Red Record / Stop Shutter
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .border(3.dp, Color.White, CircleShape)
                            .clickable(enabled = state.countdownValue == null) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (state.isRecording) {
                                    refPlayer.pause()
                                    if (isVideoMode) {
                                        try {
                                            activeCameraRecording?.stop()
                                            onMarkCameraStopped()
                                        } catch (_: Exception) {
                                        }
                                    } else {
                                        onStopAudioOnly()
                                    }
                                } else {
                                    onStartCountdownAndRecord { targetFile ->
                                        if (isVideoMode) {
                                            startCameraXRecording(targetFile)
                                        } else {
                                            refPlayer.seekTo(0L)
                                            refPlayer.play()
                                        }
                                    }
                                }
                            }
                            .testTag("reaction_shutter_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (state.isRecording) 30.dp else 58.dp)
                                .clip(RoundedCornerShape(if (state.isRecording) 8.dp else 29.dp))
                                .background(SadaTheme.extendedColors.recordActive)
                        )
                    }

                    // Right slot: Pause/Resume during recording, else Switch Camera (video mode)
                    if (state.isRecording) {
                        Surface(
                            shape = CircleShape,
                            color = if (state.isPaused) {
                                SadaTheme.extendedColors.recordPaused
                            } else {
                                Color.White.copy(alpha = 0.14f)
                            }
                        ) {
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (state.isPaused) {
                                        if (isVideoMode) {
                                            try { activeCameraRecording?.resume() } catch (_: Exception) {}
                                        }
                                        onResumeRecording()
                                    } else {
                                        if (isVideoMode) {
                                            try { activeCameraRecording?.pause() } catch (_: Exception) {}
                                        }
                                        onPauseRecording()
                                    }
                                },
                                modifier = Modifier
                                    .size(52.dp)
                                    .testTag("reaction_pause_resume_button")
                            ) {
                                Icon(
                                    imageVector = if (state.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = stringResource(
                                        if (state.isPaused) R.string.record_resume else R.string.record_pause
                                    ),
                                    tint = if (state.isPaused) Color.Black else Color.White
                                )
                            }
                        }
                    } else if (isVideoMode) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.14f)
                        ) {
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleCamera()
                                },
                                modifier = Modifier
                                    .size(52.dp)
                                    .testTag("reaction_switch_camera_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Cameraswitch,
                                    contentDescription = stringResource(R.string.reaction_switch_camera_cd),
                                    tint = Color.White
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.size(52.dp))
                    }
                }
            }
        }
    }
}
