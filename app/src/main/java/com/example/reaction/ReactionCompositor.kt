package com.example.reaction

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.OverlaySettings
import androidx.media3.common.VideoCompositorSettings
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(UnstableApi::class)
class ReactionCompositor(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeTransformer: Transformer? = null
    private var progressRunnable: Runnable? = null

    private val reactionDir: File
        get() = File(context.cacheDir, "reaction").apply { if (!exists()) mkdirs() }

    private val fileProviderAuthority: String
        get() = "${context.packageName}.fileprovider"

    fun createCaptureTempFile(isAudioOnly: Boolean): File {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val ext = if (isAudioOnly) "m4a" else "mp4"
        return File(reactionDir, "raw_reaction_${stamp}.${ext}")
    }

    fun createExportOutputFile(prefix: String = "mosajel_reaction"): File {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return File(reactionDir, "${prefix}_${stamp}.mp4")
    }

    fun mergeReaction(
        referenceVideoUri: Uri,
        recordedReactionFile: File,
        layout: ReactionLayout,
        captureMode: ReactionCaptureMode,
        outputWidth: Int,
        outputHeight: Int,
        pipNormalizedX: Float,
        pipNormalizedY: Float,
        referenceVolume: Float,
        autoDucking: Boolean,
        clipDurationMs: Long,
        onProgress: (Float) -> Unit,
        onComplete: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        cancel()
        val outputFile = createExportOutputFile()
        val safeClipDurationMs = clipDurationMs.coerceIn(1000L, ReactionUiState.MAX_REACTION_DURATION_MS)
        val effectiveRefGain = (if (autoDucking) referenceVolume * 0.45f else referenceVolume)
            .coerceIn(0f, 1f)

        val refMediaItem = MediaItem.Builder()
            .setUri(referenceVideoUri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(0L)
                    .setEndPositionMs(safeClipDurationMs)
                    .build()
            )
            .build()

        val refAudioProcessors = buildList<AudioProcessor> {
            if (effectiveRefGain < 0.99f) {
                add(createGainProcessor(effectiveRefGain))
            }
        }

        val refEditedItem = EditedMediaItem.Builder(refMediaItem)
            .setRemoveAudio(effectiveRefGain <= 0.01f)
            .setEffects(
                Effects(
                    refAudioProcessors,
                    emptyList()
                )
            )
            .build()

        val reactionMediaItem = MediaItem.fromUri(Uri.fromFile(recordedReactionFile))
        val reactionEditedItem = EditedMediaItem.Builder(reactionMediaItem)
            .setEffects(Effects(emptyList(), emptyList()))
            .build()

        val composition = if (captureMode == ReactionCaptureMode.AUDIO_ONLY) {
            val videoSeq = EditedMediaItemSequence.withAudioAndVideoFrom(listOf(refEditedItem))
            val audioSeq = EditedMediaItemSequence.withAudioFrom(listOf(reactionEditedItem))
            Composition.Builder(videoSeq, audioSeq)
                .setEffects(
                    Effects(
                        emptyList(),
                        listOf(
                            Presentation.createForWidthAndHeight(
                                outputWidth,
                                outputHeight,
                                Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                            )
                        )
                    )
                )
                .build()
        } else {
            val refSequence = EditedMediaItemSequence.withAudioAndVideoFrom(listOf(refEditedItem))
            val reactionSequence = EditedMediaItemSequence.withAudioAndVideoFrom(listOf(reactionEditedItem))

            val compositorSettings = buildVideoCompositorSettings(
                layout = layout,
                outputWidth = outputWidth,
                outputHeight = outputHeight,
                pipNormalizedX = pipNormalizedX,
                pipNormalizedY = pipNormalizedY
            )

            // Order: for PIP, reference draws behind (index 0) and reaction draws on top (index 1)
            Composition.Builder(refSequence, reactionSequence)
                .setVideoCompositorSettings(compositorSettings)
                .build()
        }

        startTransformer(
            composition = composition,
            outputFile = outputFile,
            onProgress = onProgress,
            onComplete = {
                onComplete(outputFile)
            },
            onError = onError
        )
    }

    fun trimVideo(
        sourceFile: File,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit,
        onComplete: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        cancel()
        val outputFile = createExportOutputFile("mosajel_trimmed")
        val clippedItem = MediaItem.Builder()
            .setUri(Uri.fromFile(sourceFile))
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs.coerceAtLeast(0L))
                    .setEndPositionMs(endMs.coerceAtLeast(startMs + 500L))
                    .build()
            )
            .build()

        val edited = EditedMediaItem.Builder(clippedItem).build()
        val sequence = EditedMediaItemSequence.withAudioAndVideoFrom(listOf(edited))
        val composition = Composition.Builder(sequence).build()

        startTransformer(
            composition = composition,
            outputFile = outputFile,
            onProgress = onProgress,
            onComplete = { onComplete(outputFile) },
            onError = onError
        )
    }

    private fun startTransformer(
        composition: Composition,
        outputFile: File,
        onProgress: (Float) -> Unit,
        onComplete: () -> Unit,
        onError: (String) -> Unit
    ) {
        mainHandler.post {
            try {
                if (outputFile.exists()) outputFile.delete()
                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            stopProgressPolling()
                            activeTransformer = null
                            onProgress(1f)
                            onComplete()
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            stopProgressPolling()
                            activeTransformer = null
                            if (outputFile.exists()) outputFile.delete()
                            onError(exportException.message ?: "Export error (${exportException.errorCode})")
                        }
                    })
                    .build()

                activeTransformer = transformer
                transformer.start(composition, outputFile.absolutePath)
                startProgressPolling(transformer, onProgress)
            } catch (e: Exception) {
                stopProgressPolling()
                activeTransformer = null
                onError(e.message ?: "Unable to start export")
            }
        }
    }

    private fun startProgressPolling(transformer: Transformer, onProgress: (Float) -> Unit) {
        stopProgressPolling()
        val holder = ProgressHolder()
        val runnable = object : Runnable {
            override fun run() {
                if (activeTransformer == null) return
                val state = transformer.getProgress(holder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress((holder.progress / 100f).coerceIn(0f, 0.99f))
                }
                if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                    mainHandler.postDelayed(this, 200L)
                }
            }
        }
        progressRunnable = runnable
        mainHandler.post(runnable)
    }

    private fun stopProgressPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    fun cancel() {
        mainHandler.post {
            stopProgressPolling()
            try {
                activeTransformer?.cancel()
            } catch (_: Exception) {
            }
            activeTransformer = null
        }
    }

    private fun buildVideoCompositorSettings(
        layout: ReactionLayout,
        outputWidth: Int,
        outputHeight: Int,
        pipNormalizedX: Float,
        pipNormalizedY: Float
    ): VideoCompositorSettings {
        val outWidth = outputWidth
        val outHeight = outputHeight
        return object : VideoCompositorSettings {
            override fun getOutputSize(inputSizes: List<Size>): Size = Size(outWidth, outHeight)

            override fun getOverlaySettings(inputId: Int, presentationTimeUs: Long): OverlaySettings {
                return when (layout) {
                    ReactionLayout.SPLIT_VERTICAL -> {
                        if (inputId == 0) {
                            // Reference video on top half
                            StaticOverlaySettings.Builder()
                                .setScale(1.0f, 0.5f)
                                .setOverlayFrameAnchor(0f, 0f)
                                .setBackgroundFrameAnchor(0f, 0.5f)
                                .build()
                        } else {
                            // Reaction camera on bottom half
                            StaticOverlaySettings.Builder()
                                .setScale(1.0f, 0.5f)
                                .setOverlayFrameAnchor(0f, 0f)
                                .setBackgroundFrameAnchor(0f, -0.5f)
                                .build()
                        }
                    }

                    ReactionLayout.SIDE_BY_SIDE -> {
                        if (inputId == 0) {
                            // Reference video on left half
                            StaticOverlaySettings.Builder()
                                .setScale(0.5f, 1.0f)
                                .setOverlayFrameAnchor(0f, 0f)
                                .setBackgroundFrameAnchor(-0.5f, 0f)
                                .build()
                        } else {
                            // Reaction camera on right half
                            StaticOverlaySettings.Builder()
                                .setScale(0.5f, 1.0f)
                                .setOverlayFrameAnchor(0f, 0f)
                                .setBackgroundFrameAnchor(0.5f, 0f)
                                .build()
                        }
                    }

                    ReactionLayout.PIP -> {
                        if (inputId == 0) {
                            // Full-screen reference video
                            StaticOverlaySettings.Builder()
                                .setScale(1.0f, 1.0f)
                                .setOverlayFrameAnchor(0f, 0f)
                                .setBackgroundFrameAnchor(0f, 0f)
                                .build()
                        } else {
                            // Map normalized UI [0..1] (top-left origin) -> NDC [-1..1] (bottom-left origin)
                            val ndcX = (pipNormalizedX.coerceIn(0.18f, 0.82f) * 2f - 1f)
                            val ndcY = (1f - pipNormalizedY.coerceIn(0.14f, 0.86f) * 2f)
                            StaticOverlaySettings.Builder()
                                .setScale(0.32f, 0.32f)
                                .setOverlayFrameAnchor(0f, 0f)
                                .setBackgroundFrameAnchor(ndcX, ndcY)
                                .build()
                        }
                    }
                }
            }
        }
    }

    private fun createGainProcessor(gain: Float): ChannelMixingAudioProcessor {
        val processor = ChannelMixingAudioProcessor()
        // Support mono and stereo gain scaling cleanly
        processor.putChannelMixingMatrix(
            ChannelMixingMatrix(1, 1, floatArrayOf(gain))
        )
        processor.putChannelMixingMatrix(
            ChannelMixingMatrix(2, 2, floatArrayOf(gain, 0f, 0f, gain))
        )
        return processor
    }

    suspend fun saveToMovies(sourceFile: File): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.exists()) { "Video file missing" }
            val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
            val displayName = "mosajel_reaction_${stamp}.mp4"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/mosajel+")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("MediaStore insert returned null")

                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                } ?: error("Unable to open MediaStore output stream")

                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                @Suppress("DEPRECATION")
                val moviesDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                    "mosajel+"
                ).apply { if (!exists()) mkdirs() }
                val dest = File(moviesDir, displayName)
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(dest).use { out ->
                        input.copyTo(out)
                    }
                }
                Uri.fromFile(dest)
            }
        }
    }

    fun buildShareIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, fileProviderAuthority, file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
