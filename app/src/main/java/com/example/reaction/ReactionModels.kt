package com.example.reaction

import android.net.Uri
import java.io.File
import kotlin.math.roundToInt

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

enum class ExportResolution(val shortSide: Int, val label: String) {
    HD_720P(shortSide = 720, label = "720p"),
    FHD_1080P(shortSide = 1080, label = "1080p")
}

enum class ReactionAspectRatio(val ratio: Float?, val label: String) {
    AUTO(ratio = null, label = "Auto"),
    RATIO_9_16(ratio = 9f / 16f, label = "9:16"),
    RATIO_16_9(ratio = 16f / 9f, label = "16:9"),
    RATIO_1_1(ratio = 1f, label = "1:1"),
    RATIO_4_5(ratio = 4f / 5f, label = "4:5");

    fun resolveFloatRatio(refWidth: Int, refHeight: Int): Float {
        return ratio ?: if (refWidth > 0 && refHeight > 0) {
            (refWidth.toFloat() / refHeight.toFloat()).coerceIn(0.45f, 2.2f)
        } else {
            9f / 16f
        }
    }

    /**
     * Computes H.264 encoder-safe even dimensions based on target short side (720p / 1080p)
     * and either the chosen fixed aspect ratio or the reference video's natural aspect ratio.
     */
    fun computeOutputSize(
        resolution: ExportResolution,
        refWidth: Int,
        refHeight: Int
    ): Pair<Int, Int> {
        val targetRatio = resolveFloatRatio(refWidth, refHeight)
        val base = resolution.shortSide
        val (rawW, rawH) = if (targetRatio >= 1f) {
            // Landscape or Square: height = base, width scales up
            (base * targetRatio).roundToInt() to base
        } else {
            // Portrait: width = base, height scales up
            base to (base / targetRatio).roundToInt()
        }
        // Align to multiples of 2 (safe for all H.264 hardware codecs)
        val safeW = ((rawW + 1) / 2 * 2).coerceIn(360, 1920)
        val safeH = ((rawH + 1) / 2 * 2).coerceIn(360, 1920)
        return safeW to safeH
    }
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
    val referenceWidth: Int = 0,
    val referenceHeight: Int = 0,
    val layout: ReactionLayout = ReactionLayout.SPLIT_VERTICAL,
    val aspectRatio: ReactionAspectRatio = ReactionAspectRatio.AUTO,
    val pipShape: PipShape = PipShape.CIRCLE,
    // Normalized PiP center position in [0.18, 0.82]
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
    val exportedWidth: Int = 0,
    val exportedHeight: Int = 0,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val savedGalleryUri: Uri? = null
) {
    val resolvedOutputSize: Pair<Int, Int>
        get() = aspectRatio.computeOutputSize(resolution, referenceWidth, referenceHeight)

    val resolvedAspectRatio: Float
        get() = aspectRatio.resolveFloatRatio(referenceWidth, referenceHeight)

    val exportedAspectRatio: Float
        get() = if (exportedWidth > 0 && exportedHeight > 0) {
            (exportedWidth.toFloat() / exportedHeight.toFloat()).coerceIn(0.45f, 2.2f)
        } else {
            resolvedAspectRatio
        }

    companion object {
        const val MAX_REACTION_DURATION_MS: Long = 120_000L // 2 minutes max for smooth v1 compositing
    }
}
