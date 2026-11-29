package com.chrono.visualizer.engine

import androidx.compose.ui.graphics.ImageBitmap
import kotlin.math.max
import kotlin.math.min

/**
 * Extracts vibrant accent colors from album artwork using Compose ImageBitmap.readPixels().
 */
object ArtworkPaletteExtractor {

    fun extractHexPalette(bitmap: ImageBitmap): List<String>? {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return null

        val pixels = IntArray(w * h)
        runCatching {
            bitmap.readPixels(pixels)
        }.onFailure {
            return null
        }

        val stepX = max(1, w / 24)
        val stepY = max(1, h / 24)
        val candidates = mutableListOf<Pair<Int, Float>>()

        for (y in 0 until h step stepY) {
            for (x in 0 until w step stepX) {
                val argb = pixels[y * w + x]
                val r = ((argb shr 16) and 0xFF) / 255f
                val g = ((argb shr 8) and 0xFF) / 255f
                val b = (argb and 0xFF) / 255f

                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                val sat = if (maxC > 0.001f) (maxC - minC) / maxC else 0f

                // Prefer saturated, mid-to-bright colors
                if (luma > 0.18f && sat > 0.22f) {
                    val score = sat * 0.7f + luma * 0.3f
                    candidates += argb to score
                }
            }
        }

        if (candidates.isEmpty()) return null

        candidates.sortByDescending { it.second }
        val distinct = mutableListOf<String>()
        distinct += "#FFFFFF"

        for ((argb, _) in candidates) {
            val hex = argbToHex(argb)
            if (hex !in distinct) {
                distinct += hex
            }
            if (distinct.size >= 8) break
        }

        while (distinct.size < 8) {
            distinct += distinct.last()
        }
        return distinct
    }

    private fun argbToHex(argb: Int): String {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return "#" +
            r.toString(16).padStart(2, '0').uppercase() +
            g.toString(16).padStart(2, '0').uppercase() +
            b.toString(16).padStart(2, '0').uppercase()
    }
}
