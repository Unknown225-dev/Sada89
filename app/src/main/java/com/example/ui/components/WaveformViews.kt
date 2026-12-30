package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.model.AudioMarker
import com.example.data.model.WaveformCodec
import com.example.ui.theme.SadaTheme
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun LiveWaveformCanvas(
    peaks: List<Float>,
    isRecording: Boolean,
    isPaused: Boolean,
    currentAmplitude: Float,
    modifier: Modifier = Modifier
) {
    val activeColor = SadaTheme.extendedColors.recordActive
    val pausedColor = SadaTheme.extendedColors.recordPaused
    val mutedColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val guideLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)

    val infiniteTransition = rememberInfiniteTransition(label = "idle_wave")
    val idlePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "idle_phase"
    )

    val barColor = when {
        isRecording -> activeColor
        isPaused -> pausedColor
        else -> mutedColor
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = if (isRecording) "Live audio waveform" else "Audio waveform"
            }
    ) {
        val w = size.width
        val h = size.height
        val centerY = h / 2f

        // Subtle ambient center glow responding to live amplitude
        if (isRecording || isPaused) {
            val glowAlpha = if (isRecording) (0.08f + currentAmplitude * 0.20f) else 0.06f
            val glowRadius = (w * 0.42f) * (0.85f + currentAmplitude * 0.25f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(barColor.copy(alpha = glowAlpha), Color.Transparent),
                    center = Offset(w / 2f, centerY),
                    radius = glowRadius.coerceAtLeast(10f)
                ),
                radius = glowRadius.coerceAtLeast(10f),
                center = Offset(w / 2f, centerY)
            )
        }

        // Studio hairline axis
        drawLine(
            color = guideLineColor,
            start = Offset(0f, centerY),
            end = Offset(w, centerY),
            strokeWidth = 1.dp.toPx()
        )

        val barWidthPx = 3.5.dp.toPx()
        val gapPx = 3.dp.toPx()
        val stepPx = barWidthPx + gapPx
        val maxBars = ((w - 8.dp.toPx()) / stepPx).toInt().coerceAtLeast(24)
        val totalSpanWidth = maxBars * stepPx - gapPx
        val startX = (w - totalSpanWidth) / 2f
        val maxHalfHeight = (h * 0.43f).coerceAtLeast(12f)
        val minHalfHeight = 2.5.dp.toPx()

        for (i in 0 until maxBars) {
            val normalizedAmp = if (isRecording || isPaused) {
                val offset = maxBars - peaks.size
                if (i >= offset && peaks.isNotEmpty()) {
                    peaks[i - offset].coerceIn(0.04f, 1f)
                } else {
                    0.04f
                }
            } else {
                // Gentle calm ambient breath when idle
                val wave = sin(idlePhase + i * 0.28f) * 0.5f + 0.5f
                val envelope = sin((i.toFloat() / (maxBars - 1)) * PI).toFloat()
                (0.06f + wave * 0.14f * envelope)
            }

            val edgeFade = when {
                i < 5 -> (i + 1) / 6f
                i > maxBars - 6 -> (maxBars - i) / 6f
                else -> 1f
            }.coerceIn(0.25f, 1f)

            val halfH = (minHalfHeight + normalizedAmp * (maxHalfHeight - minHalfHeight)).coerceAtLeast(minHalfHeight)
            val x = startX + i * stepPx

            val alpha = if (isRecording || isPaused) {
                val filled = i >= (maxBars - peaks.size)
                if (filled) (0.45f + normalizedAmp * 0.55f) * edgeFade else 0.20f * edgeFade
            } else {
                0.42f * edgeFade
            }

            drawRoundRect(
                color = barColor.copy(alpha = alpha),
                topLeft = Offset(x, centerY - halfH),
                size = Size(barWidthPx, halfH * 2f),
                cornerRadius = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)
            )
        }
    }
}

@Composable
fun MiniPlaybackWaveform(
    encodedPeaks: String,
    progressFraction: Float,
    durationMs: Long,
    markers: List<AudioMarker>,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val playedColor = SadaTheme.extendedColors.playbackWave
    val unplayedColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)
    val markerColor = SadaTheme.extendedColors.recordPaused
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val bars = androidx.compose.runtime.remember(encodedPeaks) {
        WaveformCodec.downsample(WaveformCodec.decode(encodedPeaks), targetBars = 48)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .pointerInput(isRtl) {
                detectTapGestures { offset ->
                    val raw = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeekFraction(if (isRtl) 1f - raw else raw)
                }
            }
            .pointerInput(isRtl) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val raw = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeekFraction(if (isRtl) 1f - raw else raw)
                }
            }
            .semantics { contentDescription = "Audio waveform seekbar" }
    ) {
        val w = size.width
        val h = size.height
        val centerY = h / 2f
        val barCount = bars.size
        val step = w / barCount.toFloat()
        val barWidth = (step * 0.56f).coerceIn(2.dp.toPx(), 4.dp.toPx())
        val maxHalfH = h * 0.42f
        val minHalfH = 2.dp.toPx()

        for (i in 0 until barCount) {
            val logicalFraction = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            val isPlayed = logicalFraction <= progressFraction
            val drawIndex = if (isRtl) (barCount - 1 - i) else i
            val x = drawIndex * step + (step - barWidth) / 2f
            val halfH = (minHalfH + bars[i] * (maxHalfH - minHalfH)).coerceAtLeast(minHalfH)

            drawRoundRect(
                color = if (isPlayed) playedColor else unplayedColor,
                topLeft = Offset(x, centerY - halfH),
                size = Size(barWidth, halfH * 2f),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }

        // Draw bookmark marker pins
        if (durationMs > 0L) {
            markers.forEach { marker ->
                val frac = (marker.timestampMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                val visualFrac = if (isRtl) 1f - frac else frac
                val mx = visualFrac * w
                drawLine(
                    color = markerColor,
                    start = Offset(mx, 0f),
                    end = Offset(mx, h),
                    strokeWidth = 1.5.dp.toPx()
                )
                drawCircle(
                    color = markerColor,
                    radius = 3.dp.toPx(),
                    center = Offset(mx, 3.dp.toPx())
                )
            }
        }
    }
}
