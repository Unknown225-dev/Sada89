package com.example.reaction

import android.app.Application
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ReactionViewModel(application: Application) : AndroidViewModel(application) {

    val compositor = ReactionCompositor(application)

    private val _state = MutableStateFlow(ReactionUiState())
    val state: StateFlow<ReactionUiState> = _state.asStateFlow()

    private var countdownJob: Job? = null
    private var timerJob: Job? = null
    private var sessionStartRealtime: Long = 0L
    private var accumulatedPausedMs: Long = 0L
    private var lastPauseStartMs: Long = 0L

    // Audio-only recorder for AUDIO_ONLY reaction mode
    private var audioOnlyRecorder: MediaRecorder? = null
    private var currentCaptureFile: File? = null

    fun onReferenceVideoPicked(uri: Uri) {
        viewModelScope.launch {
            val meta = withContext(Dispatchers.IO) {
                extractVideoMetadata(uri)
            }
            _state.update {
                it.copy(
                    referenceVideoUri = uri,
                    referenceFileName = meta.displayName,
                    referenceDurationMs = meta.durationMs,
                    referenceWidth = meta.width,
                    referenceHeight = meta.height,
                    errorMessage = null
                )
            }
        }
    }

    fun setLayout(layout: ReactionLayout) {
        _state.update { it.copy(layout = layout) }
    }

    fun setAspectRatio(aspectRatio: ReactionAspectRatio) {
        _state.update { it.copy(aspectRatio = aspectRatio) }
    }

    fun setPipShape(shape: PipShape) {
        _state.update { it.copy(pipShape = shape) }
    }

    fun updatePipPosition(normalizedX: Float, normalizedY: Float) {
        _state.update {
            it.copy(
                pipNormalizedX = normalizedX.coerceIn(0.18f, 0.82f),
                pipNormalizedY = normalizedY.coerceIn(0.14f, 0.86f)
            )
        }
    }

    fun setCaptureMode(mode: ReactionCaptureMode) {
        _state.update { it.copy(captureMode = mode) }
    }

    fun setResolution(resolution: ExportResolution) {
        _state.update { it.copy(resolution = resolution) }
    }

    fun setReferenceVolume(volume: Float) {
        _state.update { it.copy(referenceVolume = volume.coerceIn(0f, 1f)) }
    }

    fun setAutoDucking(enabled: Boolean) {
        _state.update { it.copy(autoDucking = enabled) }
    }

    fun toggleCamera() {
        _state.update { it.copy(isFrontCamera = !it.isFrontCamera) }
    }

    fun toggleMicMute() {
        _state.update { it.copy(isMicMuted = !it.isMicMuted) }
    }

    fun openStudio() {
        if (_state.value.referenceVideoUri == null) return
        _state.update {
            it.copy(
                stage = ReactionStage.STUDIO,
                errorMessage = null,
                elapsedMs = 0L,
                isRecording = false,
                isPaused = false,
                countdownValue = null
            )
        }
    }

    fun backToSetup() {
        cancelTimersAndAudioRecorder()
        compositor.cancel()
        _state.update {
            it.copy(
                stage = ReactionStage.SETUP,
                isRecording = false,
                isPaused = false,
                countdownValue = null,
                elapsedMs = 0L,
                errorMessage = null
            )
        }
    }

    fun startCountdownAndRecord(onReadyToRecord: (File) -> Unit) {
        if (_state.value.isRecording || _state.value.countdownValue != null) return
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            for (sec in 3 downTo 1) {
                _state.update { it.copy(countdownValue = sec) }
                delay(900L)
            }
            _state.update { it.copy(countdownValue = null) }

            val targetFile = compositor.createCaptureTempFile(
                isAudioOnly = _state.value.captureMode == ReactionCaptureMode.AUDIO_ONLY
            )
            currentCaptureFile = targetFile
            sessionStartRealtime = SystemClock.elapsedRealtime()
            accumulatedPausedMs = 0L
            lastPauseStartMs = 0L

            if (_state.value.captureMode == ReactionCaptureMode.AUDIO_ONLY) {
                val started = startAudioOnlyRecorder(targetFile)
                if (!started) return@launch
            }

            _state.update {
                it.copy(
                    isRecording = true,
                    isPaused = false,
                    elapsedMs = 0L,
                    recordedFilePath = targetFile.absolutePath,
                    errorMessage = null
                )
            }
            onReadyToRecord(targetFile)
            startElapsedTicker()
        }
    }

    fun pauseRecording() {
        if (!_state.value.isRecording || _state.value.isPaused) return
        lastPauseStartMs = SystemClock.elapsedRealtime()
        if (_state.value.captureMode == ReactionCaptureMode.AUDIO_ONLY) {
            try {
                audioOnlyRecorder?.pause()
            } catch (_: Exception) {
            }
        }
        _state.update { it.copy(isPaused = true) }
    }

    fun resumeRecording() {
        if (!_state.value.isRecording || !_state.value.isPaused) return
        if (lastPauseStartMs > 0L) {
            accumulatedPausedMs += SystemClock.elapsedRealtime() - lastPauseStartMs
            lastPauseStartMs = 0L
        }
        if (_state.value.captureMode == ReactionCaptureMode.AUDIO_ONLY) {
            try {
                audioOnlyRecorder?.resume()
            } catch (_: Exception) {
            }
        }
        _state.update { it.copy(isPaused = false) }
    }

    fun stopAudioOnlyAndMerge() {
        val elapsed = computeElapsedMs()
        stopAudioOnlyRecorder()
        timerJob?.cancel()
        val file = currentCaptureFile ?: return
        onReactionCaptureFinalized(file, elapsed)
    }

    fun markCaptureStoppedForCameraX() {
        timerJob?.cancel()
        _state.update { it.copy(isRecording = false, isPaused = false) }
    }

    fun onReactionCaptureFinalized(recordedFile: File, durationMs: Long = computeElapsedMs()) {
        timerJob?.cancel()
        countdownJob?.cancel()
        val current = _state.value
        val refUri = current.referenceVideoUri ?: return

        if (!recordedFile.exists() || recordedFile.length() == 0L) {
            _state.update {
                it.copy(
                    isRecording = false,
                    isPaused = false,
                    errorMessage = "Captured file is empty"
                )
            }
            return
        }

        val clipMs = durationMs.coerceAtLeast(1000L).coerceAtMost(current.maxDurationMs)

        _state.update {
            it.copy(
                stage = ReactionStage.MERGING,
                isRecording = false,
                isPaused = false,
                mergeProgress = 0.04f,
                errorMessage = null,
                recordedFilePath = recordedFile.absolutePath,
                savedGalleryUri = null
            )
        }

        val (outW, outH) = current.resolvedOutputSize

        compositor.mergeReaction(
            referenceVideoUri = refUri,
            recordedReactionFile = recordedFile,
            layout = current.layout,
            captureMode = current.captureMode,
            outputWidth = outW,
            outputHeight = outH,
            pipNormalizedX = current.pipNormalizedX,
            pipNormalizedY = current.pipNormalizedY,
            referenceVolume = current.referenceVolume,
            autoDucking = current.autoDucking,
            clipDurationMs = clipMs,
            onProgress = { progress ->
                _state.update { it.copy(mergeProgress = progress) }
            },
            onComplete = { mergedFile ->
                viewModelScope.launch {
                    val realDuration = withContext(Dispatchers.IO) {
                        extractFileDurationMs(mergedFile)
                    }.coerceAtLeast(clipMs)
                    _state.update {
                        it.copy(
                            stage = ReactionStage.REVIEW,
                            exportedVideoFile = mergedFile,
                            exportedDurationMs = realDuration,
                            exportedWidth = outW,
                            exportedHeight = outH,
                            trimStartMs = 0L,
                            trimEndMs = realDuration,
                            mergeProgress = 1f,
                            isTrimming = false
                        )
                    }
                }
            },
            onError = { err ->
                _state.update {
                    it.copy(
                        stage = ReactionStage.STUDIO,
                        mergeProgress = 0f,
                        errorMessage = err
                    )
                }
            }
        )
    }

    fun cancelMerge() {
        compositor.cancel()
        _state.update {
            it.copy(
                stage = ReactionStage.STUDIO,
                mergeProgress = 0f,
                isTrimming = false
            )
        }
    }

    fun updateTrimRange(startMs: Long, endMs: Long) {
        val total = _state.value.exportedDurationMs.coerceAtLeast(1000L)
        val clampedStart = startMs.coerceIn(0L, total - 500L)
        val clampedEnd = endMs.coerceIn(clampedStart + 500L, total)
        _state.update { it.copy(trimStartMs = clampedStart, trimEndMs = clampedEnd) }
    }

    fun applyTrim() {
        val current = _state.value
        val source = current.exportedVideoFile ?: return
        if (current.trimStartMs <= 100L && current.trimEndMs >= current.exportedDurationMs - 100L) {
            return
        }
        _state.update {
            it.copy(
                stage = ReactionStage.MERGING,
                isTrimming = true,
                mergeProgress = 0.05f
            )
        }
        compositor.trimVideo(
            sourceFile = source,
            startMs = current.trimStartMs,
            endMs = current.trimEndMs,
            onProgress = { p -> _state.update { it.copy(mergeProgress = p) } },
            onComplete = { trimmed ->
                viewModelScope.launch {
                    val dur = withContext(Dispatchers.IO) { extractFileDurationMs(trimmed) }
                        .coerceAtLeast(current.trimEndMs - current.trimStartMs)
                    _state.update {
                        it.copy(
                            stage = ReactionStage.REVIEW,
                            exportedVideoFile = trimmed,
                            exportedDurationMs = dur,
                            trimStartMs = 0L,
                            trimEndMs = dur,
                            savedGalleryUri = null,
                            isTrimming = false
                        )
                    }
                }
            },
            onError = { err ->
                _state.update {
                    it.copy(
                        stage = ReactionStage.REVIEW,
                        errorMessage = err,
                        isTrimming = false
                    )
                }
            }
        )
    }

    fun saveExportedToMovies(onResult: (Result<Uri>) -> Unit) {
        val file = _state.value.exportedVideoFile ?: return
        viewModelScope.launch {
            val result = compositor.saveToMovies(file)
            result.onSuccess { uri ->
                _state.update { it.copy(savedGalleryUri = uri) }
            }
            onResult(result)
        }
    }

    fun buildShareIntent(): Intent? {
        val file = _state.value.exportedVideoFile ?: return null
        return compositor.buildShareIntent(file)
    }

    fun reportError(message: String) {
        _state.update { it.copy(errorMessage = message) }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private fun startAudioOnlyRecorder(outputFile: File): Boolean {
        return try {
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(getApplication())
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44100)
                setAudioEncodingBitRate(128000)
                setAudioChannels(1)
                setOutputFile(outputFile.absolutePath)
                prepare()
                start()
            }
            audioOnlyRecorder = recorder
            true
        } catch (e: Exception) {
            _state.update { it.copy(errorMessage = e.message ?: "Audio recorder failed") }
            false
        }
    }

    private fun stopAudioOnlyRecorder() {
        audioOnlyRecorder?.let { mr ->
            try { mr.stop() } catch (_: Exception) {}
            try { mr.reset() } catch (_: Exception) {}
            try { mr.release() } catch (_: Exception) {}
        }
        audioOnlyRecorder = null
    }

    private fun startElapsedTicker() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive && _state.value.isRecording) {
                val elapsed = computeElapsedMs()
                _state.update { it.copy(elapsedMs = elapsed) }
                if (elapsed >= _state.value.maxDurationMs) {
                    if (_state.value.captureMode == ReactionCaptureMode.AUDIO_ONLY) {
                        stopAudioOnlyAndMerge()
                    }
                    break
                }
                delay(100L)
            }
        }
    }

    private fun computeElapsedMs(): Long {
        if (sessionStartRealtime == 0L) return 0L
        val now = if (_state.value.isPaused && lastPauseStartMs > 0L) {
            lastPauseStartMs
        } else {
            SystemClock.elapsedRealtime()
        }
        return (now - sessionStartRealtime - accumulatedPausedMs).coerceAtLeast(0L)
    }

    private data class VideoMetadata(
        val displayName: String,
        val durationMs: Long,
        val width: Int,
        val height: Int
    )

    private fun extractVideoMetadata(uri: Uri): VideoMetadata {
        val resolver = getApplication<Application>().contentResolver
        var displayName = "reference_video.mp4"
        try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        displayName = cursor.getString(idx) ?: displayName
                    }
                }
            }
        } catch (_: Exception) {
        }
        var durationMs = 0L
        var width = 0
        var height = 0
        try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(getApplication(), uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            retriever.release()
            if (rotation == 90 || rotation == 270) {
                width = rawH
                height = rawW
            } else {
                width = rawW
                height = rawH
            }
        } catch (_: Exception) {
        }
        return VideoMetadata(displayName, durationMs, width, height)
    }

    private fun extractFileDurationMs(file: File): Long {
        return try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(file.absolutePath)
            val raw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            retriever.release()
            raw?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    private fun cancelTimersAndAudioRecorder() {
        countdownJob?.cancel()
        timerJob?.cancel()
        stopAudioOnlyRecorder()
    }

    override fun onCleared() {
        cancelTimersAndAudioRecorder()
        compositor.cancel()
        super.onCleared()
    }
}
