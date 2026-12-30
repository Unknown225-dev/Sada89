package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

/**
 * Uncompressed 16-bit PCM WAV recorder built on AudioRecord with pause/resume
 * and exact RIFF/WAVE header patching upon completion.
 */
class WavAudioRecorder(
    private val outputFile: File,
    private val sampleRate: Int,
    private val channels: Int,
    private val onAmplitude: (Float) -> Unit
) {
    private val isRecording = AtomicBoolean(false)
    private val isPaused = AtomicBoolean(false)
    private var audioRecord: AudioRecord? = null
    private var writerThread: Thread? = null
    private var totalAudioBytes: Long = 0L

    @SuppressLint("MissingPermission")
    fun start() {
        val channelConfig = if (channels == 2) {
            AudioFormat.CHANNEL_IN_STEREO
        } else {
            AudioFormat.CHANNEL_IN_MONO
        }
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
            .coerceAtLeast(sampleRate / 10 * channels * 2)
        val bufferSize = minBuf * 2

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            channelConfig,
            audioFormat,
            bufferSize
        )
        check(recorder.state == AudioRecord.STATE_INITIALIZED) {
            "AudioRecord failed to initialize for $sampleRate Hz / $channels ch"
        }

        audioRecord = recorder
        isRecording.set(true)
        isPaused.set(false)
        totalAudioBytes = 0L

        writerThread = Thread({
            val buffer = ByteArray(bufferSize)
            RandomAccessFile(outputFile, "rw").use { raf ->
                raf.setLength(0L)
                // Reserve 44-byte RIFF/WAVE header
                raf.write(ByteArray(44))
                recorder.startRecording()

                while (isRecording.get()) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        if (!isPaused.get()) {
                            raf.write(buffer, 0, read)
                            totalAudioBytes += read
                            onAmplitude(calculateNormalizedRms(buffer, read))
                        } else {
                            onAmplitude(0f)
                        }
                    }
                }

                writeWavHeader(
                    raf = raf,
                    totalAudioLen = totalAudioBytes,
                    sampleRate = sampleRate,
                    channels = channels,
                    bitsPerSample = 16
                )
            }
        }, "SadaWavWriter").apply { start() }
    }

    fun pause() {
        isPaused.set(true)
        onAmplitude(0f)
    }

    fun resume() {
        isPaused.set(false)
    }

    fun stop() {
        isRecording.set(false)
        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        try {
            writerThread?.join(2000L)
        } catch (_: Exception) {
        }
        try {
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null
        writerThread = null
    }

    private fun calculateNormalizedRms(pcmBytes: ByteArray, length: Int): Float {
        val sampleCount = length / 2
        if (sampleCount == 0) return 0f
        var sumSq = 0.0
        var i = 0
        while (i + 1 < length) {
            val low = pcmBytes[i].toInt() and 0xFF
            val high = pcmBytes[i + 1].toInt()
            val sample = ((high shl 8) or low).toShort().toDouble()
            sumSq += sample * sample
            i += 2
        }
        val rms = sqrt(sumSq / sampleCount)
        // Normalize against practical vocal dynamic range
        return (rms / 12000.0).toFloat().coerceIn(0f, 1f)
    }

    private fun writeWavHeader(
        raf: RandomAccessFile,
        totalAudioLen: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        val byteRate = sampleRate.toLong() * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val totalDataLen = totalAudioLen + 36

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(totalDataLen.toInt())
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM chunk size
        header.putShort(1) // AudioFormat 1 = PCM
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate.toInt())
        header.putShort(blockAlign)
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(totalAudioLen.toInt())

        raf.seek(0L)
        raf.write(header.array())
    }
}
