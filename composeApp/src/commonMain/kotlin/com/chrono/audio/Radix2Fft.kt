package com.chrono.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin

/**
 * Zero-allocation radix-2 Cooley-Tukey FFT (N = 2048) with precomputed Hann window
 * and twiddle factors for real-time audio analysis.
 */
class Radix2Fft(val size: Int = 2048) {
    private val bits = Integer.numberOfTrailingZeros(size)
    private val hannWindow = FloatArray(size) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (size - 1)))).toFloat()
    }
    private val bitRev = IntArray(size) { i ->
        var x = i
        var r = 0
        for (b in 0 until bits) {
            r = (r shl 1) or (x and 1)
            x = x shr 1
        }
        r
    }

    private val cosTable = FloatArray(size / 2) { k -> cos(-2.0 * PI * k / size).toFloat() }
    private val sinTable = FloatArray(size / 2) { k -> sin(-2.0 * PI * k / size).toFloat() }

    private val real = FloatArray(size)
    private val imag = FloatArray(size)
    private val prevSpec = FloatArray(size / 2)

    var lastOnset: Float = 0f
        private set
    var lastLoudness: Float = 0f
        private set
    var lastCentroid: Float = 0f
        private set

    private var autoGain = 1.0f

    fun computeMagnitudes(
        pcmRing: FloatArray,
        writePos: Int,
        outMagnitudes: FloatArray,
        sampleRate: Int,
        enableAutoGain: Boolean = true,
    ) {
        var rmsSum = 0f
        val mask = size - 1
        for (i in 0 until size) {
            val s = pcmRing[(writePos + i) and mask]
            rmsSum += s * s
            val rev = bitRev[i]
            real[rev] = s * hannWindow[i]
            imag[rev] = 0f
        }

        val rms = kotlin.math.sqrt(rmsSum / size)
        lastLoudness = rms.coerceIn(0f, 1f)

        if (enableAutoGain && rms > 0.004f) {
            val targetGain = (0.18f / rms).coerceIn(0.6f, 4.5f)
            autoGain += (targetGain - autoGain) * 0.04f
        } else if (!enableAutoGain) {
            autoGain = 1.0f
        }

        // Iterative Cooley-Tukey butterfly
        var len = 2
        while (len <= size) {
            val half = len shr 1
            val step = size / len
            var start = 0
            while (start < size) {
                var twiddleIdx = 0
                for (j in 0 until half) {
                    val i1 = start + j
                    val i2 = i1 + half
                    val wr = cosTable[twiddleIdx]
                    val wi = sinTable[twiddleIdx]
                    val tr = wr * real[i2] - wi * imag[i2]
                    val ti = wr * imag[i2] + wi * real[i2]
                    real[i2] = real[i1] - tr
                    imag[i2] = imag[i1] - ti
                    real[i1] += tr
                    imag[i1] += ti
                    twiddleIdx += step
                }
                start += len
            }
            len = len shl 1
        }

        val halfSize = minOf(size / 2, outMagnitudes.size)
        val normScale = (2.0f / size) * autoGain
        var fluxSum = 0f
        var weightedFreqSum = 0f
        var magTotal = 0f
        val binHz = sampleRate.toFloat() / size

        for (k in 0 until halfSize) {
            val mag = hypot(real[k], imag[k]) * normScale
            // Log-compressed perceptual scaling into [0, 1]
            val logMag = if (mag > 0.0005f) (log10(1f + mag * 42f) / 1.65f).coerceIn(0f, 1f) else 0f
            outMagnitudes[k] = logMag

            val diff = logMag - prevSpec[k]
            if (diff > 0f) fluxSum += diff
            prevSpec[k] = logMag

            weightedFreqSum += logMag * (k * binHz)
            magTotal += logMag
        }

        lastOnset = (fluxSum / 24f).coerceIn(0f, 1.5f)
        lastCentroid = if (magTotal > 0.01f) ((weightedFreqSum / magTotal) / 10000f).coerceIn(0f, 1f) else 0f
    }
}
