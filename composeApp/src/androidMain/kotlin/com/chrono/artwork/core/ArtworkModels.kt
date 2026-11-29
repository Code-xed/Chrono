@file:Suppress("unused")

package com.chrono.artwork.core

/**
 * Shared value types for the animated-artwork pipeline.
 *
 * Nothing in this package knows about HTTP, the database, or Android UI; these
 * types are the contract between the individual stages.
 */

/** The two animated artwork streams Apple exposes in `editorialVideo`. */
enum class ArtworkOrientation(val metadataKey: String) {
    SQUARE("motionDetailSquare"),
    PORTRAIT("motionDetailTall");

    companion object {
        fun fromKey(key: String): ArtworkOrientation? =
            values().firstOrNull { it.metadataKey.equals(key, ignoreCase = true) }
    }
}

/** A search/lookup result from the iTunes Search or Lookup API. */
data class AlbumInfo(
    val collectionId: String,
    val name: String,
    val artistName: String,
    val artworkUrl: String?,
    val releaseDate: String?,
    val storefront: String,
    val collectionViewUrl: String? = null,
    val trackCount: Int? = null,
    val primaryGenreName: String? = null,
)

/** An album URL (or raw id) that has been resolved into id + storefront. */
data class AlbumRef(
    val albumId: String,
    val storefront: String,
    val sourceInput: String,
)

/** One `editorialVideo` entry from the AMP catalog response. */
data class EditorialVideo(
    val orientation: ArtworkOrientation,
    val metadataKey: String,
    val hlsUrl: String,
    val previewFrameUrl: String? = null,
    val previewWidth: Int? = null,
    val previewHeight: Int? = null,
) {
    /** Apple's preview frame URL is a template; fill in the requested size. */
    fun frameUrl(width: Int, height: Int): String? =
        previewFrameUrl
            ?.replace("{w}", width.toString(), ignoreCase = true)
            ?.replace("{h}", height.toString(), ignoreCase = true)
}

/** Metadata returned by the AMP endpoint for a single album. */
data class AnimatedAlbumMetadata(
    val albumId: String,
    val storefront: String,
    val name: String?,
    val artistName: String?,
    val videos: List<EditorialVideo>,
    val fetchedAtMs: Long = System.currentTimeMillis(),
) {
    val hasAnimatedArtwork: Boolean get() = videos.isNotEmpty()

    fun forOrientation(orientation: ArtworkOrientation): EditorialVideo? =
        videos.firstOrNull { it.orientation == orientation }
}

enum class VideoShape { SQUARE, PORTRAIT, LANDSCAPE, UNKNOWN }

/** A single `#EXT-X-STREAM-INF` variant from an Apple HLS master playlist. */
data class VideoVariant(
    val url: String,
    val width: Int,
    val height: Int,
    val bandwidth: Int,
    val averageBandwidth: Int? = null,
    val codecs: String? = null,
    val frameRate: Double? = null,
    val videoRange: String? = null,
    val stableVariantId: String? = null,
) {
    val shape: VideoShape
        get() = when {
            width <= 0 || height <= 0 -> VideoShape.UNKNOWN
            width == height -> VideoShape.SQUARE
            height > width -> VideoShape.PORTRAIT
            else -> VideoShape.LANDSCAPE
        }

    val label: String get() = "${width}x${height}"
}

/** How a direct MP4 URL was obtained from a media playlist. */
enum class Mp4Source {
    /** `#EXT-X-MAP:URI="...mp4"` – the file contains the full fragmented MP4. */
    HLS_MAP_URI,
    /** The first segment URI pointed at a `.mp4` file. */
    HLS_SEGMENT_URI,
    /** No single MP4 could be derived; keep the original HLS URL for playback. */
    NONE,
}

/**
 * A user-selectable variant after the media playlist has been inspected.
 *
 * [originalUrl] always keeps the Apple HLS variant URL; [directMp4Url] is only
 * set when Apple's playlist actually revealed a downloadable MP4. No MP4 URL
 * is ever synthesised from an album id.
 */
data class ResolvedVideoVariant(
    val variant: VideoVariant,
    val orientation: ArtworkOrientation,
    val originalUrl: String,
    val directMp4Url: String?,
    val mp4Source: Mp4Source,
) {
    val downloadSupported: Boolean get() = !directMp4Url.isNullOrBlank()
    /** Prefer the local/direct MP4; fall back to HLS when no MP4 exists. */
    val playbackUrl: String get() = directMp4Url ?: originalUrl
}

/** A download request that can also be serialised into WorkManager input data. */
data class ArtworkDownloadRequest(
    val albumId: String,
    val orientation: ArtworkOrientation,
    val variant: VideoVariant,
    val directMp4Url: String,
) {
    val cacheKey: String
        get() = listOf(
            albumId,
            orientation.metadataKey,
            variant.width.toString(),
            variant.height.toString(),
            qualityTag(variant),
        ).joinToString("_")

    companion object {
        /** Distinguishes H.264/HEVC variants that share the same resolution. */
        fun qualityTag(variant: VideoVariant): String {
            val codec = variant.codecs?.lowercase().orEmpty()
            val family = when {
                codec.startsWith("hvc") || codec.startsWith("hev") -> "hevc"
                codec.startsWith("avc") -> "h264"
                else -> "v${variant.bandwidth / 1000}"
            }
            return family
        }
    }
}

data class DownloadProgress(
    val bytesRead: Long,
    val totalBytes: Long,
) {
    val fraction: Float
        get() = if (totalBytes > 0) (bytesRead.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f

    val isIndeterminate: Boolean get() = totalBytes <= 0L
}

sealed class DownloadEvent {
    object Starting : DownloadEvent()
    data class Progress(val progress: DownloadProgress) : DownloadEvent()
    data class Ready(val file: java.io.File) : DownloadEvent()
    data class Failed(val error: Throwable) : DownloadEvent()
    object Cancelled : DownloadEvent()
}

sealed class PlaybackState {
    object Idle : PlaybackState()
    object Buffering : PlaybackState()
    object Playing : PlaybackState()
    data class Error(val message: String) : PlaybackState()
}
