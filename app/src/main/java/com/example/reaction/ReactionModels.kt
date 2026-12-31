package com.example.reaction

import android.net.Uri
import java.io.File

enum class ReactionLayout {
    SPLIT_VERTICAL,
    PIP,
    SIDE_BY_SIDE
}

enum class PipShape {
    CIRCLE,
    ROUNDED_SQUARE
}

enum class ReactionCaptureMode {
    VIDEO_AND_AUDIO,
    AUDIO_ONLY
}

enum class ExportResolution(val width: Int, val height: Int, val label: String) {
    HD_720P(width = 720, height = 1280, label = "720p"),
    FHD_1080P(width = 1080, height = 1920, label = "1080p")
}

enum class ReactionStage {
    SETUP,
    STUDIO,
    MERGING,
    REVIEW
}

data class ReactionUiState(
    val stage: ReactionStage = ReactionStage.SETUP,
    val referenceVideoUri: Uri? = null,
    val referenceFileName: String = "",
    val referenceDurationMs: Long = 0L,
    val layout: ReactionLayout = ReactionLayout.SPLIT_VERTICAL,
    val pipShape: PipShape = PipShape.CIRCLE,
    // Normalized PiP center position in [0.15, 0.85]
    val pipNormalizedX: Float = 0.76f,
    val pipNormalizedY: Float = 0.24f,
    val captureMode: ReactionCaptureMode = ReactionCaptureMode.VIDEO_AND_AUDIO,
    val resolution: ExportResolution = ExportResolution.HD_720P,
    val referenceVolume: Float = 0.7f,
    val autoDucking: Boolean = true,
    val isFrontCamera: Boolean = true,
    val isMicMuted: Boolean = false,
    val countdownValue: Int? = null,
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val elapsedMs: Long = 0L,
    val maxDurationMs: Long = MAX_REACTION_DURATION_MS,
    val recordedFilePath: String? = null,
    val mergeProgress: Float = 0f,
    val isTrimming: Boolean = false,
    val errorMessage: String? = null,
    val exportedVideoFile: File? = null,
    val exportedDurationMs: Long = 0L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val savedGalleryUri: Uri? = null
) {
    companion object {
        const val MAX_REACTION_DURATION_MS: Long = 120_000L // 2 minutes max for smooth v1 compositing
    }
}
