package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject

enum class AudioFormat(
    val extension: String,
    val mimeType: String,
    val label: String,
    val shortLabel: String
) {
    M4A(
        extension = "m4a",
        mimeType = "audio/mp4",
        label = "M4A / AAC",
        shortLabel = "M4A"
    ),
    WAV(
        extension = "wav",
        mimeType = "audio/wav",
        label = "WAV (PCM)",
        shortLabel = "WAV"
    ),
    OPUS(
        extension = "ogg",
        mimeType = "audio/ogg",
        label = "OGG / OPUS",
        shortLabel = "OPUS"
    );

    companion object {
        fun fromName(value: String?): AudioFormat =
            entries.firstOrNull { it.name == value } ?: M4A
    }
}

enum class AudioChannelMode(val count: Int) {
    MONO(1),
    STEREO(2);

    companion object {
        fun fromCount(count: Int): AudioChannelMode =
            if (count == 2) STEREO else MONO
    }
}

enum class StorageMode {
    INTERNAL,
    SAF,
    SD_EXTERNAL;

    companion object {
        fun fromName(value: String?): StorageMode =
            entries.firstOrNull { it.name == value } ?: INTERNAL
    }
}

enum class NamingPattern {
    DATE_TIME,
    PREFIX_DATE,
    SEQUENTIAL;

    companion object {
        fun fromName(value: String?): NamingPattern =
            entries.firstOrNull { it.name == value } ?: PREFIX_DATE
    }
}

enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM;

    companion object {
        fun fromName(value: String?): ThemeMode =
            entries.firstOrNull { it.name == value } ?: DARK
    }
}

enum class LanguageMode {
    SYSTEM,
    ARABIC,
    ENGLISH;

    companion object {
        fun fromName(value: String?): LanguageMode =
            entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

enum class SortOrder {
    NEWEST,
    OLDEST,
    LONGEST,
    LARGEST
}

enum class StorageWarningLevel {
    NORMAL,
    LOW,
    CRITICAL
}

data class AudioMarker(
    val timestampMs: Long,
    val label: String = ""
) {
    companion object {
        fun toJson(markers: List<AudioMarker>): String {
            val array = JSONArray()
            markers.forEach { marker ->
                val obj = JSONObject()
                obj.put("t", marker.timestampMs)
                obj.put("l", marker.label)
                array.put(obj)
            }
            return array.toString()
        }

        fun fromJson(raw: String?): List<AudioMarker> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                val array = JSONArray(raw)
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        add(
                            AudioMarker(
                                timestampMs = obj.optLong("t", 0L),
                                label = obj.optString("l", "")
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

object WaveformCodec {
    fun encode(peaks: List<Float>): String {
        if (peaks.isEmpty()) return ""
        return peaks.joinToString(",") { value ->
            value.coerceIn(0f, 1f).let { ((it * 100).toInt()).toString() }
        }
    }

    fun decode(raw: String?): List<Float> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(",")
            .mapNotNull { it.trim().toIntOrNull()?.div(100f)?.coerceIn(0f, 1f) }
    }

    fun downsample(peaks: List<Float>, targetBars: Int): List<Float> {
        if (peaks.isEmpty()) return List(targetBars) { 0.14f }
        if (peaks.size == targetBars) return peaks
        if (peaks.size < targetBars) {
            return List(targetBars) { idx ->
                val srcPos = idx.toFloat() / (targetBars - 1).coerceAtLeast(1) * (peaks.size - 1)
                val low = srcPos.toInt().coerceIn(0, peaks.lastIndex)
                val high = (low + 1).coerceIn(0, peaks.lastIndex)
                val frac = srcPos - low
                (peaks[low] * (1f - frac) + peaks[high] * frac).coerceIn(0.08f, 1f)
            }
        }
        val bucketSize = peaks.size.toFloat() / targetBars
        return List(targetBars) { idx ->
            val start = (idx * bucketSize).toInt().coerceIn(0, peaks.lastIndex)
            val end = (((idx + 1) * bucketSize).toInt()).coerceIn(start + 1, peaks.size)
            var peak = 0f
            for (i in start until end) {
                if (peaks[i] > peak) peak = peaks[i]
            }
            peak.coerceIn(0.08f, 1f)
        }
    }
}

data class RecordingSettings(
    val format: AudioFormat = AudioFormat.M4A,
    val sampleRate: Int = 44100,
    val bitrate: Int = 128000,
    val channelMode: AudioChannelMode = AudioChannelMode.MONO,
    val storageMode: StorageMode = StorageMode.INTERNAL,
    val safTreeUri: String? = null,
    val safDisplayName: String? = null,
    val namingPattern: NamingPattern = NamingPattern.PREFIX_DATE,
    val namingPrefix: String = "Sada",
    val nextSequenceNumber: Int = 1,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val languageMode: LanguageMode = LanguageMode.SYSTEM
)

data class StorageInfo(
    val availableBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val usedByRecordingsBytes: Long = 0L,
    val warningLevel: StorageWarningLevel = StorageWarningLevel.NORMAL,
    val sdCardAvailable: Boolean = false,
    val activeLocationLabel: String = ""
)

sealed interface RecordingPhase {
    data object Idle : RecordingPhase
    data object Recording : RecordingPhase
    data object Paused : RecordingPhase
    data object Saving : RecordingPhase
    data class Error(val message: String) : RecordingPhase
}

data class LiveRecordingState(
    val phase: RecordingPhase = RecordingPhase.Idle,
    val elapsedMs: Long = 0L,
    val currentAmplitude: Float = 0f,
    val liveWaveform: List<Float> = emptyList(),
    val markers: List<AudioMarker> = emptyList(),
    val activeFormat: AudioFormat = AudioFormat.M4A,
    val usedOpusFallback: Boolean = false,
    val selectedFolderId: Long? = null,
    val activeTitle: String = ""
)

data class PlaybackState(
    val recordingId: Long? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val error: String? = null
)
