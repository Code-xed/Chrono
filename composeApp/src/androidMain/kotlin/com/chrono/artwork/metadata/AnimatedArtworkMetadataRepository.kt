@file:Suppress("unused")

package com.chrono.artwork.metadata

import android.util.Log
import com.chrono.artwork.core.ARTWORK_TAG
import com.chrono.artwork.core.ARTWORK_USER_AGENT
import com.chrono.artwork.core.AnimatedAlbumMetadata
import com.chrono.artwork.core.AppleArtworkNetwork
import com.chrono.artwork.core.ArtworkMetadataException
import com.chrono.artwork.core.HttpException
import com.chrono.artwork.core.awaitResponse
import com.chrono.artwork.core.str
import com.chrono.artwork.token.DeveloperTokenProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Stage 3: AMP catalog request with `extend=editorialVideo`.
 *
 * Authorization uses the extracted developer token. A 401/403 triggers one
 * forced token refresh so an expired cached token cannot poison the pipeline.
 */
class AnimatedArtworkMetadataRepository(
    private val tokenProvider: DeveloperTokenProvider,
    private val cache: MetadataCache,
    private val client: OkHttpClient = AppleArtworkNetwork.client,
) {
    suspend fun load(
        storefront: String,
        albumId: String,
        forceRefresh: Boolean = false,
    ): AnimatedAlbumMetadata = withContext(Dispatchers.IO) {
        val keyStorefront = storefront.ifBlank { "us" }.lowercase()
        if (!forceRefresh) {
            val cached = cache.load(keyStorefront, albumId)
            if (cached != null) {
                val parsed = runCatching { buildMetadata(cached, keyStorefront, albumId) }
                    .onFailure { Log.w(ARTWORK_TAG, "Ignoring corrupt cached metadata: ${it.message}") }
                    .getOrNull()
                if (parsed != null) return@withContext parsed
                cache.clear(keyStorefront, albumId)
            }
        }
        fetch(keyStorefront, albumId, forceRefresh)
    }

    private suspend fun fetch(storefront: String, albumId: String, forceRefresh: Boolean): AnimatedAlbumMetadata {
        var token = tokenProvider.getToken(forceRefresh)
        var response = execute(storefront, albumId, token)

        if (response.code in setOf(401, 403) && !forceRefresh) {
            Log.i(ARTWORK_TAG, "AMP rejected the cached token (${response.code}); refreshing")
            response.close()
            token = tokenProvider.getToken(true)
            response = execute(storefront, albumId, token)
        }

        response.use { resp ->
            if (!resp.isSuccessful) throw HttpException(resp.code, resp.request.url.toString())
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) throw ArtworkMetadataException("Empty AMP response")
            cache.save(storefront, albumId, body)
            return buildMetadata(body, storefront, albumId)
        }
    }

    private suspend fun execute(storefront: String, albumId: String, token: String) =
        client.newCall(
            Request.Builder()
                .url(ampUrl(storefront, albumId))
                .header("Authorization", "Bearer $token")
                .header("Origin", "https://music.apple.com")
                .header("Referer", "https://music.apple.com/")
                .header("Accept", "application/json")
                .header("User-Agent", ARTWORK_USER_AGENT)
                .build()
        ).awaitResponse()

    private fun ampUrl(storefront: String, albumId: String) = HttpUrl.Builder()
        .scheme("https")
        .host("amp-api.music.apple.com")
        .addPathSegment("v1")
        .addPathSegment("catalog")
        .addPathSegment(storefront)
        .addPathSegment("albums")
        .addPathSegment(albumId)
        .addQueryParameter("extend", "editorialVideo")
        .build()

    private fun buildMetadata(body: String, storefront: String, albumId: String): AnimatedAlbumMetadata {
        val videos = EditorialVideoParser.parse(body)
        val data = runCatching { JSONObject(body).optJSONArray("data")?.optJSONObject(0) }.getOrNull()
        val attributes = data?.optJSONObject("attributes")
        return AnimatedAlbumMetadata(
            albumId = albumId,
            storefront = storefront,
            name = attributes?.str("name"),
            artistName = attributes?.str("artistName"),
            videos = videos,
        )
    }
}
