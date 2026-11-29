package com.chrono.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * In-pipeline Media3 AudioProcessor tap that computes 2048-point FFT, onset flux,
 * loudness, and beat phase directly from ExoPlayer PCM without requiring RECORD_AUDIO.
 */
@OptIn(UnstableApi::class)
class ChronoFftAudioProcessor : AudioProcessor {

    companion object {
        const val FFT_SIZE = 2048
        const val HOP_SIZE = 1024 // 50% overlap

        /** Shared singleton tap so MediaSessionService and UI share zero-copy FFT frames. */
        val shared = ChronoFftAudioProcessor()
    }

    private var inputFormat = AudioFormat.NOT_SET
    private var outputFormat = AudioFormat.NOT_SET
    private var outputBuffer: ByteBuffer = AudioProcessor.EMPTY_BUFFER
    private var inputEnded = false

    private val fft = Radix2Fft(FFT_SIZE)
    private val pcmRing = FloatArray(FFT_SIZE)
    private var writePos = 0
    private var samplesSinceHop = 0

    // Double-buffered magnitude arrays (zero copyOf() per callback)
    private val bufA = FloatArray(FFT_SIZE / 2)
    private val bufB = FloatArray(FFT_SIZE / 2)
    private var useBufA = true
    private var seq = 0L

    private var beatPhase = 0f
    private var estimatedBpm = 124f
    private var lastOnsetTimeMs = 0L

    private val _fftFrame = MutableStateFlow(AudioFftFrame(magnitudes = bufA))
    val fftFrame: StateFlow<AudioFftFrame> = _fftFrame.asStateFlow()

    @Volatile
    var isTapEnabled: Boolean = true

    override fun configure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioFormat.NOT_SET
        }
        inputFormat = inputAudioFormat
        outputFormat = inputAudioFormat
        return outputFormat
    }

    override fun isActive(): Boolean = outputFormat != AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        // Ensure outputBuffer passes audio through unmodified
        if (outputBuffer.capacity() < remaining) {
            outputBuffer = ByteBuffer.allocateDirect(remaining).order(ByteOrder.nativeOrder())
        } else {
            outputBuffer.clear()
        }

        val readSlice = inputBuffer.asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN)
        outputBuffer.put(inputBuffer)
        outputBuffer.flip()

        if (!isTapEnabled) return

        val channels = inputFormat.channelCount.coerceAtLeast(1)
        val sampleRate = inputFormat.sampleRate.coerceAtLeast(22050)
        val frameBytes = channels * 2
        val frameCount = remaining / frameBytes
        val mask = FFT_SIZE - 1

        for (f in 0 until frameCount) {
            var mono = 0f
            for (ch in 0 until channels) {
                if (readSlice.remaining() >= 2) {
                    mono += readSlice.short / 32768f
                }
            }
            mono /= channels
            pcmRing[writePos] = mono
            writePos = (writePos + 1) and mask
            samplesSinceHop++

            if (samplesSinceHop >= HOP_SIZE) {
                samplesSinceHop = 0
                val targetBuf = if (useBufA) bufA else bufB
                useBufA = !useBufA

                fft.computeMagnitudes(
                    pcmRing = pcmRing,
                    writePos = writePos,
                    outMagnitudes = targetBuf,
                    sampleRate = sampleRate,
                    enableAutoGain = true
                )

                val nowMs = System.currentTimeMillis()
                val hopSec = HOP_SIZE.toFloat() / sampleRate.toFloat()
                if (fft.lastOnset > 0.45f && nowMs - lastOnsetTimeMs in 260L..1000L) {
                    val instantBpm = (60_000f / (nowMs - lastOnsetTimeMs)).coerceIn(70f, 180f)
                    estimatedBpm += (instantBpm - estimatedBpm) * 0.18f
                    lastOnsetTimeMs = nowMs
                } else if (fft.lastOnset > 0.45f && nowMs - lastOnsetTimeMs > 1000L) {
                    lastOnsetTimeMs = nowMs
                }
                beatPhase = (beatPhase + (estimatedBpm / 60f) * hopSec) % 1f

                seq++
                _fftFrame.value = AudioFftFrame(
                    magnitudes = targetBuf,
                    sampleRate = sampleRate,
                    isActive = true,
                    onset = fft.lastOnset,
                    beatPhase = beatPhase,
                    bpm = estimatedBpm,
                    loudness = fft.lastLoudness,
                    centroid = fft.lastCentroid,
                    sequence = seq,
                )
            }
        }
    }

    override fun queueEndOfStream() {
        inputEnded = true
    }

    override fun getOutput(): ByteBuffer {
        val out = outputBuffer
        outputBuffer = AudioProcessor.EMPTY_BUFFER
        return out
    }

    override fun isEnded(): Boolean = inputEnded && outputBuffer === AudioProcessor.EMPTY_BUFFER

    override fun flush() {
        outputBuffer = AudioProcessor.EMPTY_BUFFER
        inputEnded = false
        samplesSinceHop = 0
    }

    override fun reset() {
        flush()
        inputFormat = AudioFormat.NOT_SET
        outputFormat = AudioFormat.NOT_SET
        pcmRing.fill(0f)
    }
}
