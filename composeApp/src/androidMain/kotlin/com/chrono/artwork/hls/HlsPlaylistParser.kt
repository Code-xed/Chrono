@file:Suppress("unused")

package com.chrono.artwork.hls

import com.chrono.artwork.core.HlsPlaylistException
import com.chrono.artwork.core.VideoVariant
import java.net.URL

/** Native, dependency-free HLS playlist parsing for Apple's mvod playlists. */
object HlsPlaylistParser {
    private val ATTRIBUTE = Regex("""([A-Za-z0-9_-]+)=("([^"]*)"|([^,]*))""")
    private val RESOLUTION = Regex("""(\d+)\s*[xX×]\s*(\d+)""")

    data class Master(val variants: List<VideoVariant>, val iFrameVariants: List<VideoVariant>)
    data class Media(
        val initializationUrl: String?,
        val segmentUrls: List<String>,
        val hasByteRanges: Boolean,
        val durationSeconds: Double,
    )

    /**
     * Parse a master playlist. I-frame (trick play) streams are returned
     * separately: they are useful for previews but must not be downloaded as
     * animated artwork.
     */
    fun parseMaster(playlistUrl: String, text: String): Master {
        if (!text.contains("#EXTM3U")) throw HlsPlaylistException("Not an HLS playlist: $playlistUrl")
        val variants = mutableListOf<VideoVariant>()
        val iframes = mutableListOf<VideoVariant>()
        var pending: Map<String, String>? = null

        text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
            when {
                line.startsWith("#EXT-X-STREAM-INF:") -> {
                    pending = parseAttributes(line.substringAfter(':'))
                }
                line.startsWith("#EXT-X-I-FRAME-STREAM-INF:") -> {
                    val attrs = parseAttributes(line.substringAfter(':'))
                    attrs["URI"]?.let { uri -> iframes += toVariant(attrs, uri, playlistUrl) }
                    pending = null
                }
                line.startsWith("#") -> Unit
                else -> {
                    pending?.let { attrs ->
                        variants += toVariant(attrs, line, playlistUrl)
                        pending = null
                    }
                }
            }
        }
        if (variants.isEmpty()) throw HlsPlaylistException("No video variants in $playlistUrl")
        return Master(variants.sortedBy { it.width }, iframes)
    }

    /** Parse a media playlist to discover the real MP4 URL behind byte ranges. */
    fun parseMedia(playlistUrl: String, text: String): Media {
        if (!text.contains("#EXTM3U")) throw HlsPlaylistException("Not an HLS media playlist: $playlistUrl")
        var initRef: String? = null
        var duration = 0.0
        var hasRanges = false
        val segments = mutableListOf<String>()

        text.lineSequence().map { it.trim() }.forEach { line ->
            when {
                line.startsWith("#EXT-X-MAP", true) -> {
                    parseAttributes(line.substringAfter(':')).let { initRef = it["URI"] }
                }
                line.startsWith("#EXT-X-BYTERANGE", true) -> hasRanges = true
                line.startsWith("#EXTINF", true) -> {
                    line.substringAfter(':').substringBefore(',').toDoubleOrNull()?.let { duration += it }
                }
                line.startsWith("#") || line.isEmpty() -> Unit
                else -> segments += line
            }
        }

        return Media(
            initializationUrl = initRef?.let { resolve(playlistUrl, it) },
            segmentUrls = segments.map { resolve(playlistUrl, it) }.distinct(),
            hasByteRanges = hasRanges,
            durationSeconds = duration,
        )
    }

    private fun toVariant(attrs: Map<String, String>, ref: String, base: String): VideoVariant {
        val resolution = RESOLUTION.find(attrs["RESOLUTION"].orEmpty())
        val width = resolution?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val height = resolution?.groupValues?.get(2)?.toIntOrNull() ?: 0
        return VideoVariant(
            url = resolve(base, ref),
            width = width,
            height = height,
            bandwidth = attrs["BANDWIDTH"]?.toIntOrNull() ?: 0,
            averageBandwidth = attrs["AVERAGE-BANDWIDTH"]?.toIntOrNull(),
            codecs = attrs["CODECS"],
            frameRate = attrs["FRAME-RATE"]?.toDoubleOrNull(),
            videoRange = attrs["VIDEO-RANGE"],
            stableVariantId = attrs["STABLE-VARIANT-ID"],
        )
    }

    private fun parseAttributes(text: String): Map<String, String> =
        ATTRIBUTE.findAll(text).associate { match ->
            match.groupValues[1] to (match.groupValues[3].ifEmpty { match.groupValues[4] })
        }

    /** Resolve absolute URLs and both relative/protocol-relative references. */
    internal fun resolve(base: String, ref: String): String {
        if (ref.startsWith("http://", true) || ref.startsWith("https://", true)) return ref
        return try {
            URL(URL(base), ref).toExternalForm()
        } catch (e: Exception) {
            throw HlsPlaylistException("Cannot resolve playlist URL '$ref' against $base", e)
        }
    }
}
