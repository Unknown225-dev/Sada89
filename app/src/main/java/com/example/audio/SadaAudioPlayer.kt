package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.example.data.local.RecordingEntity
import com.example.data.model.PlaybackState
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

class SadaAudioPlayer(
    private val context: Context,
    private val storageManager: StorageManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    fun togglePlay(recording: RecordingEntity) {
        val current = _state.value
        if (current.recordingId == recording.id) {
            if (current.isPlaying) {
                pause()
            } else {
                resume()
            }
            return
        }
        play(recording)
    }

    fun play(recording: RecordingEntity, startPositionMs: Long = 0L) {
        stop()
        val uri = storageManager.getPlayableUri(recording)
        if (uri == null) {
            _state.value = PlaybackState(
                recordingId = recording.id,
                error = "File not found"
            )
            return
        }

        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(context, uri)
                setOnPreparedListener { mp ->
                    if (startPositionMs > 0L) {
                        mp.seekTo(startPositionMs.toInt().coerceAtMost(mp.duration))
                    }
                    mp.start()
                    _state.value = PlaybackState(
                        recordingId = recording.id,
                        isPlaying = true,
                        positionMs = mp.currentPosition.toLong(),
                        durationMs = mp.duration.toLong().coerceAtLeast(recording.durationMs)
                    )
                    startProgressTicker()
                }
                setOnCompletionListener {
                    progressJob?.cancel()
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            positionMs = 0L
                        )
                    }
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    _state.value = PlaybackState(
                        recordingId = recording.id,
                        error = "Playback error"
                    )
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            stop()
            _state.value = PlaybackState(
                recordingId = recording.id,
                error = e.message ?: "Unable to play audio"
            )
        }
    }

    fun pause() {
        try {
            mediaPlayer?.takeIf { it.isPlaying }?.pause()
            progressJob?.cancel()
            _state.update { it.copy(isPlaying = false) }
        } catch (_: Exception) {
        }
    }

    fun resume() {
        try {
            mediaPlayer?.start()
            _state.update { it.copy(isPlaying = true) }
            startProgressTicker()
        } catch (_: Exception) {
        }
    }

    fun seekTo(recording: RecordingEntity, positionMs: Long) {
        val current = _state.value
        if (current.recordingId == recording.id && mediaPlayer != null) {
            val duration = current.durationMs.coerceAtLeast(1L)
            val clamped = positionMs.coerceIn(0L, duration)
            try {
                mediaPlayer?.seekTo(clamped.toInt())
                _state.update { it.copy(positionMs = clamped) }
            } catch (_: Exception) {
            }
        } else {
            play(recording, positionMs)
        }
    }

    fun stopIfPlaying(recordingId: Long) {
        if (_state.value.recordingId == recordingId) {
            stop()
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        mediaPlayer?.let { mp ->
            try {
                if (mp.isPlaying) mp.stop()
            } catch (_: Exception) {
            }
            try {
                mp.release()
            } catch (_: Exception) {
            }
        }
        mediaPlayer = null
        _state.value = PlaybackState()
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val mp = mediaPlayer
                if (mp != null && _state.value.isPlaying) {
                    val pos = try {
                        mp.currentPosition.toLong()
                    } catch (_: Exception) {
                        0L
                    }
                    _state.update { it.copy(positionMs = pos) }
                }
                delay(40L)
            }
        }
    }
}
