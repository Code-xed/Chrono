@file:Suppress("unused")

package com.chrono.artwork.download

import android.util.Log
import com.chrono.artwork.core.ARTWORK_TAG
import com.chrono.artwork.core.ARTWORK_USER_AGENT
import com.chrono.artwork.core.ArtworkDownloadException
import com.chrono.artwork.core.ArtworkDownloadRequest
import com.chrono.artwork.core.DownloadProgress
import com.chrono.artwork.core.NoMp4VariantException
import com.chrono.artwork.core.ResolvedVideoVariant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

/**
 * Stage 5: streaming downloads directly from mvod.itunes.apple.com.
 *
 * - no full-file buffering (8 KiB streaming copy loop)
 * - cancellation via coroutine scope or [cancel]
 * - progress callbacks throttled to ~10 Hz
 * - retries for transient IO / 5xx / 429 failures with exponential backoff
 * - no redownload when a verified cache file already exists
 */
class AnimatedArtworkDownloader(
    private val client: OkHttpClient,
    private val cache: AnimatedArtworkCache,
) {
    private val activeCalls = ConcurrentHashMap<String, okhttp3.Call>()

    suspend fun download(
        request: ArtworkDownloadRequest,
        onProgress: ((DownloadProgress) -> Unit)? = null,
    ): File = withContext(Dispatchers.IO) {
        val target = cache.fileFor(request)
        cache.find(
            request.albumId,
            request.orientation,
            request.variant.width,
            request.variant.height,
        )?.let { existing ->
            Log.d(ARTWORK_TAG, "Cache hit: ${existing.name}")
            onProgress?.invoke(DownloadProgress(existing.length(), existing.length()))
            return@withContext existing
        }

        val temp = cache.tempFileFor(request)
        if (temp.exists()) temp.delete()
        val key = request.cacheKey

        var lastError: Throwable? = null
        for (attempt in 0 until MAX_ATTEMPTS) {
            ensureActive()
            if (attempt > 0) {
                val backoff = RETRY_BASE_MS * (1L shl (attempt - 1))
                delay(min(backoff, RETRY_MAX_MS))
            }

            val call = client.newCall(
                Request.Builder()
                    .url(request.directMp4Url)
                    .header("User-Agent", ARTWORK_USER_AGENT)
                    .header("Accept", "video/mp4,*/*")
                    .build()
            )
            activeCalls[key] = call

            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        val retryable = response.code == 429 || response.code in 500..599
                        throw IOException("HTTP ${response.code} from ${request.directMp4Url}" +
                            if (retryable) "" else " (not retryable)")
                    }
                    val body = response.body
                        ?: throw IOException("Empty response body from ${request.directMp4Url}")
                    val total = if (body.contentLength() > 0) body.contentLength() else 0L
                    var copied = 0L
                    var lastReport = 0L

                    BufferedInputStream(body.byteStream(), BUFFER_SIZE).use { input ->
                        BufferedOutputStream(FileOutputStream(temp), BUFFER_SIZE).use { output ->
                            val buffer = ByteArray(BUFFER_SIZE)
                            while (true) {
                                ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                copied += read
                                val now = System.currentTimeMillis()
                                if (onProgress != null && now - lastReport >= PROGRESS_INTERVAL_MS) {
                                    lastReport = now
                                    onProgress(DownloadProgress(copied, total))
                                }
                            }
                            output.flush()
                        }
                    }
                    if (temp.length() <= 0L) throw IOException("Downloaded file is empty")
                    if (total > 0L && copied != total) {
                        throw IOException("Incomplete download: $copied of $total bytes")
                    }
                }
                val published = cache.publish(temp, target)
                cache.prune()
                onProgress?.invoke(DownloadProgress(published.length(), published.length()))
                activeCalls.remove(key)
                return@withContext published
            } catch (e: CancellationException) {
                temp.delete()
                activeCalls.remove(key)
                throw e
            } catch (e: IOException) {
                lastError = e
                temp.delete()
                activeCalls.remove(key)
                val retryable = e.message?.contains("(not retryable)") != true
                Log.w(ARTWORK_TAG, "Download attempt ${attempt + 1}/$MAX_ATTEMPTS failed: ${e.message}")
                if (!retryable) break
            } finally {
                activeCalls.remove(key)
            }
        }
        throw ArtworkDownloadException(
            "Failed to download animated artwork after $MAX_ATTEMPTS attempts: ${lastError?.message}",
            lastError,
        )
    }

    /** Cancel an in-flight download by its cache key. */
    fun cancel(cacheKey: String) {
        activeCalls[cacheKey]?.let {
            Log.d(ARTWORK_TAG, "Cancelling download $cacheKey")
            it.cancel()
        }
    }

    fun cancelAll() = activeCalls.keys.toList().forEach(::cancel)

    companion object {
        private const val MAX_ATTEMPTS = 3
        private const val RETRY_BASE_MS = 500L
        private const val RETRY_MAX_MS = 4_000L
        private const val BUFFER_SIZE = 8 * 1024
        private const val PROGRESS_INTERVAL_MS = 100L

        /** Build a request from the resolver result, or fail gracefully. */
        fun requestFor(
            albumId: String,
            resolved: ResolvedVideoVariant,
        ): ArtworkDownloadRequest {
            val url = resolved.directMp4Url
                ?: throw NoMp4VariantException(
                    "Apple did not expose a direct MP4 for ${resolved.variant.label} " +
                        "(${(resolved.mp4Source.name)}). Play the HLS URL instead."
                )
            return ArtworkDownloadRequest(albumId, resolved.orientation, resolved.variant, url)
        }
    }
}
