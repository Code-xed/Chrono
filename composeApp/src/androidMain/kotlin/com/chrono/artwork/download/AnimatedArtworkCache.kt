@file:Suppress("unused")

package com.chrono.artwork.download

import android.content.Context
import com.chrono.artwork.core.ArtworkDownloadRequest
import com.chrono.artwork.core.ArtworkOrientation
import java.io.File

/**
 * Cache identity = album id + artwork orientation + resolution (+ codec tag).
 * Files are written to a temp name first and renamed atomically, so a cancelled
 * download can never be mistaken for a complete video.
 */
class AnimatedArtworkCache(context: Context) {
    private val root = File(context.applicationContext.cacheDir, "apple-animated-artwork")

    init {
        if (!root.exists()) root.mkdirs()
    }

    fun fileFor(request: ArtworkDownloadRequest): File =
        File(root, "${sanitize(request.cacheKey)}.mp4")

    fun find(
        albumId: String,
        orientation: ArtworkOrientation,
        width: Int,
        height: Int,
    ): File? {
        if (!root.exists()) return null
        val prefix = "${sanitize(albumId)}_${orientation.metadataKey}_${width}x${height}_"
        return root.listFiles { file ->
            file.isFile && file.name.startsWith(prefix) &&
                file.name.endsWith(".mp4", ignoreCase = true) && file.length() > 0L
        }?.maxByOrNull { it.lastModified() }
    }

    fun tempFileFor(request: ArtworkDownloadRequest): File =
        File(root, "${sanitize(request.cacheKey)}.part")

    fun publish(temp: File, target: File): File {
        if (!root.exists()) root.mkdirs()
        if (target.exists() && !target.delete()) {
            throw IllegalStateException("Could not replace cached file: ${target.name}")
        }
        if (!temp.renameTo(target)) {
            throw IllegalStateException("Could not publish downloaded file: ${target.name}")
        }
        return target
    }

    /** Keep the cache bounded; oldest files go first. */
    fun prune(maxBytes: Long = DEFAULT_MAX_BYTES) {
        val files = root.listFiles { it.isFile && it.name.endsWith(".mp4", true) }
            ?.sortedBy { it.lastModified() }
            ?: return
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= maxBytes) break
            total -= file.length()
            file.delete()
        }
        // Never remove a temp file that another download may still be writing.
        root.listFiles {
            it.isFile && it.name.endsWith(".part", true) &&
                System.currentTimeMillis() - it.lastModified() > STALE_TEMP_MS
        }?.forEach { it.delete() }
    }

    private fun sanitize(value: String): String =
        value.replace(Regex("[^A-Za-z0-9._-]"), "_").take(160)

    companion object {
        const val DEFAULT_MAX_BYTES = 250L * 1024 * 1024
        private const val STALE_TEMP_MS = 10L * 60 * 1000
    }
}
