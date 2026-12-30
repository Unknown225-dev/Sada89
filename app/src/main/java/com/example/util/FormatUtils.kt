package com.example.util

import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FormatUtils {
    private val sizeDecimalFormat = DecimalFormat("#.#")

    fun formatDurationWithMs(durationMs: Long): String {
        val safe = durationMs.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val minutes = (safe % 3_600_000L) / 60_000L
        val seconds = (safe % 60_000L) / 1_000L
        val centis = (safe % 1_000L) / 10L
        return if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d.%02d", hours, minutes, seconds, centis)
        } else {
            String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, centis)
        }
    }

    fun formatDurationShort(durationMs: Long): String {
        val safe = durationMs.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val minutes = (safe % 3_600_000L) / 60_000L
        val seconds = (safe % 60_000L) / 1_000L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            safe >= gb -> "${sizeDecimalFormat.format(safe / gb)} GB"
            safe >= mb -> "${sizeDecimalFormat.format(safe / mb)} MB"
            safe >= kb -> "${sizeDecimalFormat.format(safe / kb)} KB"
            else -> "$safe B"
        }
    }

    fun formatSampleRateKhz(sampleRate: Int): String {
        return when (sampleRate) {
            44100 -> "44.1"
            48000 -> "48"
            22050 -> "22.05"
            16000 -> "16"
            else -> (sampleRate / 1000f).toString()
        }
    }

    fun formatBitrateKbps(bitrate: Int): String = "${bitrate / 1000} kbps"

    fun formatDateTime(epochMs: Long, locale: Locale): String {
        val formatter = SimpleDateFormat("MMM d, yyyy · HH:mm", locale)
        return formatter.format(Date(epochMs))
    }
}
