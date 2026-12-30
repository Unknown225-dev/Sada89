package com.example.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import com.example.data.local.RecordingEntity
import com.example.data.model.AudioFormat
import com.example.data.model.AudioMarker
import com.example.data.model.LiveRecordingState
import com.example.data.model.RecordingPhase
import com.example.data.model.RecordingSettings
import com.example.data.model.WaveformCodec
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.RecordingRepository
import com.example.data.storage.StorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.sqrt

/**
 * Unified recording engine managing M4A/AAC, OGG/OPUS (API 29+ with fallback),
 * and uncompressed WAV capture, live 60fps-ready amplitude sampling, markers,
 * and final persistence via StorageManager + Room.
 */
class SadaAudioEngine(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val storageManager: StorageManager,
    private val recordingRepository: RecordingRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(LiveRecordingState())
    val state: StateFlow<LiveRecordingState> = _state.asStateFlow()

    private var mediaRecorder: MediaRecorder? = null
    private var wavRecorder: WavAudioRecorder? = null
    private var stagingFile: File? = null
    private var activeSettings: RecordingSettings = RecordingSettings()
    private var effectiveFormat: AudioFormat = AudioFormat.M4A
    private var sessionStartElapsedRealtime: Long = 0L
    private var accumulatedPausedMs: Long = 0L
    private var lastPauseStartMs: Long = 0L
    private var tickerJob: Job? = null

    @Volatile
    private var latestWavAmplitude: Float = 0f

    private val fullWaveformPeaks = mutableListOf<Float>()
    private val sessionMarkers = mutableListOf<AudioMarker>()
    private var smoothedAmp: Float = 0f

    fun selectTargetFolder(folderId: Long?) {
        _state.update { it.copy(selectedFolderId = folderId) }
    }

    suspend fun startRecording(folderId: Long? = _state.value.selectedFolderId): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (_state.value.phase is RecordingPhase.Recording ||
                _state.value.phase is RecordingPhase.Paused
            ) {
                return@withContext Result.success(Unit)
            }

            runCatching {
                val settings = settingsRepository.getCurrentSettings()
                activeSettings = settings

                val usedFallback = settings.format == AudioFormat.OPUS &&
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                effectiveFormat = if (usedFallback) AudioFormat.M4A else settings.format

                val tempFile = storageManager.createStagingFile(effectiveFormat)
                stagingFile = tempFile

                fullWaveformPeaks.clear()
                sessionMarkers.clear()
                smoothedAmp = 0f
                latestWavAmplitude = 0f

                when (effectiveFormat) {
                    AudioFormat.WAV -> {
                        val recorder = WavAudioRecorder(
                            outputFile = tempFile,
                            sampleRate = settings.sampleRate,
                            channels = settings.channelMode.count,
                            onAmplitude = { amp -> latestWavAmplitude = amp }
                        )
                        recorder.start()
                        wavRecorder = recorder
                    }
                    AudioFormat.M4A, AudioFormat.OPUS -> {
                        val recorder = createMediaRecorder(tempFile, effectiveFormat, settings)
                        recorder.prepare()
                        recorder.start()
                        mediaRecorder = recorder
                    }
                }

                sessionStartElapsedRealtime = SystemClock.elapsedRealtime()
                accumulatedPausedMs = 0L
                lastPauseStartMs = 0L

                val previewTitle = storageManager.buildBaseName(
                    pattern = settings.namingPattern,
                    prefix = settings.namingPrefix,
                    sequenceNumber = settings.nextSequenceNumber
                )

                _state.value = LiveRecordingState(
                    phase = RecordingPhase.Recording,
                    elapsedMs = 0L,
                    currentAmplitude = 0f,
                    liveWaveform = emptyList(),
                    markers = emptyList(),
                    activeFormat = effectiveFormat,
                    usedOpusFallback = usedFallback,
                    selectedFolderId = folderId,
                    activeTitle = previewTitle
                )

                startTicker()
            }.onFailure { error ->
                cleanupRecorders()
                stagingFile?.delete()
                stagingFile = null
                _state.update {
                    it.copy(phase = RecordingPhase.Error(error.message ?: "Unable to start recording"))
                }
            }
        }

    fun pauseRecording() {
        if (_state.value.phase !is RecordingPhase.Recording) return
        try {
            when (effectiveFormat) {
                AudioFormat.WAV -> wavRecorder?.pause()
                AudioFormat.M4A, AudioFormat.OPUS -> mediaRecorder?.pause()
            }
            lastPauseStartMs = SystemClock.elapsedRealtime()
            smoothedAmp = 0f
            _state.update { it.copy(phase = RecordingPhase.Paused, currentAmplitude = 0f) }
        } catch (e: Exception) {
            _state.update { it.copy(phase = RecordingPhase.Error(e.message ?: "Pause failed")) }
        }
    }

    fun resumeRecording() {
        if (_state.value.phase !is RecordingPhase.Paused) return
        try {
            when (effectiveFormat) {
                AudioFormat.WAV -> wavRecorder?.resume()
                AudioFormat.M4A, AudioFormat.OPUS -> mediaRecorder?.resume()
            }
            if (lastPauseStartMs > 0L) {
                accumulatedPausedMs += (SystemClock.elapsedRealtime() - lastPauseStartMs)
                lastPauseStartMs = 0L
            }
            _state.update { it.copy(phase = RecordingPhase.Recording) }
        } catch (e: Exception) {
            _state.update { it.copy(phase = RecordingPhase.Error(e.message ?: "Resume failed")) }
        }
    }

    fun addBookmark(defaultLabelPrefix: String = "Marker"): AudioMarker? {
        val phase = _state.value.phase
        if (phase !is RecordingPhase.Recording && phase !is RecordingPhase.Paused) return null
        val timestamp = currentElapsedMs()
        val marker = AudioMarker(
            timestampMs = timestamp,
            label = "$defaultLabelPrefix ${sessionMarkers.size + 1}"
        )
        sessionMarkers.add(marker)
        _state.update { it.copy(markers = sessionMarkers.toList()) }
        return marker
    }

    suspend fun stopAndSave(): Result<RecordingEntity> = withContext(Dispatchers.IO) {
        val currentPhase = _state.value.phase
        if (currentPhase !is RecordingPhase.Recording && currentPhase !is RecordingPhase.Paused) {
            return@withContext Result.failure(IllegalStateException("Not recording"))
        }

        val finalDuration = currentElapsedMs()
        val targetFolderId = _state.value.selectedFolderId
        val settings = activeSettings
        val format = effectiveFormat
        val tempFile = stagingFile

        tickerJob?.cancel()
        tickerJob = null
        _state.update { it.copy(phase = RecordingPhase.Saving, currentAmplitude = 0f) }

        runCatching {
            stopRecordersSafely()

            requireNotNull(tempFile) { "Temporary audio file missing" }
            require(tempFile.exists() && tempFile.length() > 0L) { "Recorded file is empty" }

            val seqNum = settingsRepository.consumeNextSequenceNumber()
            val baseName = storageManager.buildBaseName(
                pattern = settings.namingPattern,
                prefix = settings.namingPrefix,
                sequenceNumber = seqNum
            )

            val saved = storageManager.persistStagedRecording(
                stagedFile = tempFile,
                format = format,
                baseName = baseName,
                settings = settings
            )

            val compressedPeaks = WaveformCodec.downsample(
                peaks = if (fullWaveformPeaks.isEmpty()) List(48) { 0.12f } else fullWaveformPeaks.toList(),
                targetBars = 64
            )

            val effectiveBitrate = if (format == AudioFormat.WAV) {
                settings.sampleRate * settings.channelMode.count * 16
            } else {
                settings.bitrate
            }

            val entity = RecordingEntity(
                title = saved.title,
                fileName = saved.fileName,
                mimeType = format.mimeType,
                formatName = format.name,
                sampleRate = settings.sampleRate,
                bitrate = effectiveBitrate,
                channels = settings.channelMode.count,
                durationMs = finalDuration.coerceAtLeast(100L),
                fileSizeBytes = saved.fileSizeBytes,
                storageMode = saved.storageMode.name,
                filePath = saved.filePath,
                contentUri = saved.contentUri,
                folderId = targetFolderId,
                waveformPeaks = WaveformCodec.encode(compressedPeaks),
                markersJson = AudioMarker.toJson(sessionMarkers.toList()),
                createdAt = System.currentTimeMillis()
            )

            val id = recordingRepository.insertRecording(entity)
            stagingFile = null
            fullWaveformPeaks.clear()
            sessionMarkers.clear()
            _state.value = LiveRecordingState(selectedFolderId = targetFolderId)
            entity.copy(id = id)
        }.onFailure { error ->
            cleanupRecorders()
            stagingFile?.delete()
            stagingFile = null
            _state.value = LiveRecordingState(
                phase = RecordingPhase.Error(error.message ?: "Failed to save recording"),
                selectedFolderId = targetFolderId
            )
        }
    }

    fun discardRecording() {
        tickerJob?.cancel()
        tickerJob = null
        val folderId = _state.value.selectedFolderId
        scope.launch(Dispatchers.IO) {
            stopRecordersSafely()
            stagingFile?.delete()
            stagingFile = null
            fullWaveformPeaks.clear()
            sessionMarkers.clear()
            _state.value = LiveRecordingState(selectedFolderId = folderId)
        }
    }

    fun clearError() {
        if (_state.value.phase is RecordingPhase.Error) {
            _state.update { it.copy(phase = RecordingPhase.Idle) }
        }
    }

    private fun createMediaRecorder(
        outputFile: File,
        format: AudioFormat,
        settings: RecordingSettings
    ): MediaRecorder {
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        return recorder.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            if (format == AudioFormat.OPUS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                setOutputFormat(MediaRecorder.OutputFormat.OGG)
                setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
                // OPUS supports 8k, 12k, 16k, 24k, 48kHz — prefer 48kHz
                setAudioSamplingRate(if (settings.sampleRate >= 48000) 48000 else 48000)
                setAudioEncodingBitRate(settings.bitrate.coerceIn(24000, 192000))
            } else {
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(settings.sampleRate)
                setAudioEncodingBitRate(settings.bitrate)
            }
            setAudioChannels(settings.channelMode.count)
            setOutputFile(outputFile.absolutePath)
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            var tickCount = 0
            while (isActive) {
                val phase = _state.value.phase
                if (phase is RecordingPhase.Recording) {
                    val elapsed = currentElapsedMs()
                    val rawAmp = sampleAmplitude()
                    // Smooth exponential attack / gentle decay for fluid 60fps-ready bars
                    smoothedAmp = if (rawAmp > smoothedAmp) {
                        smoothedAmp * 0.35f + rawAmp * 0.65f
                    } else {
                        smoothedAmp * 0.78f + rawAmp * 0.22f
                    }
                    // Append peak to live waveform ring every 2 ticks (~33ms)
                    tickCount++
                    if (tickCount % 2 == 0) {
                        val bar = smoothedAmp.coerceIn(0.05f, 1f)
                        fullWaveformPeaks.add(bar)
                        // Prevent unbounded memory on multi-hour recordings
                        if (fullWaveformPeaks.size > 4000) {
                            val compressed = WaveformCodec.downsample(fullWaveformPeaks, 2000)
                            fullWaveformPeaks.clear()
                            fullWaveformPeaks.addAll(compressed)
                        }
                        val tail = if (fullWaveformPeaks.size > LIVE_WINDOW_BARS) {
                            fullWaveformPeaks.subList(
                                fullWaveformPeaks.size - LIVE_WINDOW_BARS,
                                fullWaveformPeaks.size
                            ).toList()
                        } else {
                            fullWaveformPeaks.toList()
                        }
                        _state.update {
                            it.copy(
                                elapsedMs = elapsed,
                                currentAmplitude = smoothedAmp,
                                liveWaveform = tail
                            )
                        }
                    } else {
                        _state.update {
                            it.copy(
                                elapsedMs = elapsed,
                                currentAmplitude = smoothedAmp
                            )
                        }
                    }
                }
                delay(16L) // ~60fps cadence
            }
        }
    }

    private fun sampleAmplitude(): Float {
        return when (effectiveFormat) {
            AudioFormat.WAV -> latestWavAmplitude
            AudioFormat.M4A, AudioFormat.OPUS -> {
                val maxAmp = try {
                    mediaRecorder?.maxAmplitude ?: 0
                } catch (_: Exception) {
                    0
                }
                // Square-root perceptual curve makes quiet voices clearly visible
                sqrt((maxAmp / 32767.0).coerceIn(0.0, 1.0)).toFloat()
            }
        }
    }

    private fun currentElapsedMs(): Long {
        if (sessionStartElapsedRealtime == 0L) return 0L
        val now = if (_state.value.phase is RecordingPhase.Paused && lastPauseStartMs > 0L) {
            lastPauseStartMs
        } else {
            SystemClock.elapsedRealtime()
        }
        return (now - sessionStartElapsedRealtime - accumulatedPausedMs).coerceAtLeast(0L)
    }

    private fun stopRecordersSafely() {
        wavRecorder?.stop()
        wavRecorder = null
        mediaRecorder?.let { mr ->
            try {
                mr.stop()
            } catch (_: Exception) {
            }
            try {
                mr.reset()
            } catch (_: Exception) {
            }
            try {
                mr.release()
            } catch (_: Exception) {
            }
        }
        mediaRecorder = null
    }

    private fun cleanupRecorders() {
        stopRecordersSafely()
    }

    companion object {
        private const val LIVE_WINDOW_BARS = 72
    }
}
