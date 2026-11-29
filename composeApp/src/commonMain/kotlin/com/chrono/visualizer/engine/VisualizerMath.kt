package com.chrono.visualizer.engine

import androidx.compose.ui.graphics.Color
import com.chrono.visualizer.model.ParametricEqBand
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

object VisualizerMath {
    const val EQ_MIN_HZ = 20f
    const val EQ_MAX_HZ = 16000f
    private val LOG_MIN_HZ = log10(EQ_MIN_HZ)
    private val LOG_MAX_HZ = log10(EQ_MAX_HZ)
    private val LN2 = ln(2.0)

    fun hzToNormLog(hz: Float): Float {
        val clamped = hz.coerceIn(EQ_MIN_HZ, EQ_MAX_HZ)
        return (log10(clamped) - LOG_MIN_HZ) / (LOG_MAX_HZ - LOG_MIN_HZ)
    }

    fun normLogToHz(norm: Float): Float {
        val t = norm.coerceIn(0f, 1f)
        return 10f.pow(LOG_MIN_HZ + t * (LOG_MAX_HZ - LOG_MIN_HZ))
    }

    fun evalParametricEQ(freqHz: Float, bands: List<ParametricEqBand>): Float {
        if (bands.isEmpty()) return 1f
        val f = max(10f, freqHz).toDouble()
        var mult = 1.0
        for (b in bands) {
            if (!b.enabled) continue
            val octDist = ln(f / max(20f, b.freq).toDouble()) / LN2
            val width = max(0.4f, b.q) * 2.2
            val bell = exp(-0.5 * octDist * octDist * width * width)
            mult *= max(0.05, 1.0 + (b.gain - 1.0) * bell)
        }
        return mult.toFloat().coerceIn(0.05f, 4.5f)
    }

    fun formatHz(hz: Float): String {
        return if (hz >= 1000f) {
            val khz = hz / 1000f
            val rounded = if (hz >= 10000f) ((khz * 10f).toInt() / 10f) else ((khz * 100f).toInt() / 100f)
            "$rounded kHz"
        } else {
            "${hz.toInt()} Hz"
        }
    }

    fun formatTime(seconds: Float): String {
        if (seconds.isNaN() || seconds.isInfinite() || seconds <= 0f) return "0:00"
        val total = seconds.toInt()
        val m = total / 60
        val s = total % 60
        return "$m:${if (s < 10) "0" else ""}$s"
    }

    fun parseHexColor(hex: String, alpha: Float = 1f): Color {
        val clean = hex.removePrefix("#").trim()
        val full = when (clean.length) {
            3 -> clean.map { "$it$it" }.joinToString("")
            6 -> clean
            else -> clean.padEnd(6, 'F').take(6)
        }
        val rgb = full.toLongOrNull(16) ?: 0xFFFFFFL
        val r = ((rgb shr 16) and 0xFF) / 255f
        val g = ((rgb shr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        return Color(r, g, b, alpha.coerceIn(0f, 1f))
    }
}
