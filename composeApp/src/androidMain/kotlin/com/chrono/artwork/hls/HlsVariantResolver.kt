@file:Suppress("unused")

package com.chrono.artwork.hls

import android.util.Log
import com.chrono.artwork.core.ARTWORK_TAG
import com.chrono.artwork.core.ArtworkOrientation
import com.chrono.artwork.core.AppleArtworkNetwork
import com.chrono.artwork.core.EditorialVideo
import com.chrono.artwork.core.Mp4Source
import com.chrono.artwork.core.ResolvedVideoVariant
import com.chrono.artwork.core.VideoShape
import com.chrono.artwork.core.VideoVariant
import com.chrono.artwork.core.getText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

/**
 * Stage 4: master playlist -> selectable variants -> real CDN MP4 URL.
 *
 * The MP4 URL comes from the *media* playlist (`#EXT-X-MAP` or a segment URI),
 * never from the album id. If Apple serves a different layout we keep the
 * original HLS URL and report that no direct MP4 is available.
 */
class HlsVariantResolver(
    private val client: OkHttpClient = AppleArtworkNetwork.client,
) {
    /** Cheap first pass: only the master playlist is fetched. */
    suspend fun listVariants(video: EditorialVideo): List<VideoVariant> = withContext(Dispatchers.IO) {
        val masterText = client.getText(video.hlsUrl)
        val master = HlsPlaylistParser.parseMaster(video.hlsUrl, masterText)

        // Prefer variants whose aspect ratio matches the artwork stream.
        val wanted = when (video.orientation) {
            ArtworkOrientation.SQUARE -> VideoShape.SQUARE
            ArtworkOrientation.PORTRAIT -> VideoShape.PORTRAIT
        }
        val matching = master.variants.filter { it.shape == wanted }
        (if (matching.isNotEmpty()) matching else master.variants)
            .sortedWith(compareBy<VideoVariant> { it.width }.thenByDescending { it.bandwidth })
    }

    /** Second pass: fetch one media playlist and derive its MP4 URL. */
    suspend fun resolve(
        video: EditorialVideo,
        variant: VideoVariant,
    ): ResolvedVideoVariant = withContext(Dispatchers.IO) {
        val mediaText = client.getText(variant.url)
        val media = HlsPlaylistParser.parseMedia(variant.url, mediaText)

        val mp4FromMap = media.initializationUrl
            ?.takeIf { isMp4(it) }
        val mp4FromSegment = media.segmentUrls.firstOrNull { isMp4(it) }

        val (url, source) = when {
            mp4FromMap != null -> mp4FromMap to Mp4Source.HLS_MAP_URI
            mp4FromSegment != null -> mp4FromSegment to Mp4Source.HLS_SEGMENT_URI
            else -> {
                Log.w(
                    ARTWORK_TAG,
                    "No single MP4 in ${variant.url} " +
                        "(segments=${media.segmentUrls.size}, byteRanges=${media.hasByteRanges}); " +
                        "keeping HLS URL for playback"
                )
                null to Mp4Source.NONE
            }
        }

        ResolvedVideoVariant(
            variant = variant,
            orientation = video.orientation,
            originalUrl = variant.url,
            directMp4Url = url,
            mp4Source = source,
        )
    }

    /** Convenience: pick a sensible default resolution (nearest to preferred). */
    fun pickDefault(variants: List<VideoVariant>, preferredWidth: Int = 486): VideoVariant? {
        if (variants.isEmpty()) return null
        return variants.minWithOrNull(
            compareBy<VideoVariant> { kotlin.math.abs(it.width - preferredWidth) }
                .thenByDescending { it.bandwidth }
        )
    }

    private fun isMp4(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#')
        return path.endsWith(".mp4", ignoreCase = true)
    }
}
