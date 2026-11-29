@file:Suppress("unused")

package com.chrono.artwork.id

import com.chrono.artwork.core.AlbumInfo
import com.chrono.artwork.core.AlbumSearchException
import com.chrono.artwork.core.AppleArtworkNetwork
import com.chrono.artwork.core.HttpException
import com.chrono.artwork.core.array
import com.chrono.artwork.core.awaitResponse
import com.chrono.artwork.core.ARTWORK_USER_AGENT
import com.chrono.artwork.core.obj
import com.chrono.artwork.core.str
import com.chrono.artwork.core.number
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import org.json.JSONObject

/**
 * Stage 1b: free iTunes Search / Lookup APIs. No developer token needed.
 *
 * Search results are returned in API relevance order and exposed to the UI so
 * the user can pick the right album instead of guessing the first hit.
 */
class ItunesAlbumResolver(
    private val client: OkHttpClient = AppleArtworkNetwork.client,
) {
    suspend fun search(
        artist: String,
        album: String,
        storefront: String = "us",
        limit: Int = 10,
    ): List<AlbumInfo> = withContext(Dispatchers.IO) {
        val term = listOf(artist.trim(), album.trim()).filter { it.isNotEmpty() }.joinToString(" ")
        if (term.isBlank()) throw AlbumSearchException("Enter an artist and/or album name")

        val url = HttpUrl.Builder()
            .scheme("https")
            .host("itunes.apple.com")
            .addPathSegment("search")
            .addQueryParameter("term", term)
            .addQueryParameter("entity", "album")
            .addQueryParameter("limit", limit.coerceIn(1, 200).toString())
            .apply { if (storefront.isNotBlank()) addQueryParameter("country", storefront) }
            .build()

        val body = getJson(url.toString())
        val results = body.array("results") ?: return@withContext emptyList()
        val parsed = mutableListOf<AlbumInfo>()
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            parsed += item.toAlbumInfo(storefront) ?: continue
        }
        parsed
    }

    /** Lookup by an id that came from a share URL. */
    suspend fun lookup(
        albumId: String,
        storefront: String? = null,
    ): AlbumInfo? = withContext(Dispatchers.IO) {
        if (albumId.isBlank()) return@withContext null
        val url = HttpUrl.Builder()
            .scheme("https")
            .host("itunes.apple.com")
            .addPathSegment("lookup")
            .addQueryParameter("id", albumId)
            .apply { if (!storefront.isNullOrBlank()) addQueryParameter("country", storefront) }
            .build()

        val body = getJson(url.toString())
        val results = body.array("results") ?: return@withContext null
        val fallbackStorefront = storefront ?: "us"
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val album = item.toAlbumInfo(fallbackStorefront) ?: continue
            if (album.collectionId == albumId) return@withContext album
        }
        // Some lookup responses only return the first matching collection.
        results.optJSONObject(0)?.toAlbumInfo(fallbackStorefront)
    }

    private suspend fun getJson(url: String): JSONObject = try {
        val request = okhttp3.Request.Builder()
            .url(url)
            .header("User-Agent", ARTWORK_USER_AGENT)
            .build()
        client.newCall(request).awaitResponse().use { response ->
            if (!response.isSuccessful) throw HttpException(response.code, url)
            val text = response.body?.string().orEmpty()
            JSONObject(text)
        }
    } catch (e: HttpException) {
        throw AlbumSearchException("iTunes API returned HTTP ${e.code}", e)
    } catch (e: Exception) {
        throw AlbumSearchException("iTunes request failed: ${e.message}", e)
    }

    private fun JSONObject.toAlbumInfo(defaultStorefront: String): AlbumInfo? {
        // Skip tracks: we only want collections (albums).
        if (str("wrapperType") == "track" && number("collectionId") == null) return null
        val id = number("collectionId")?.toString() ?: return null
        val name = str("collectionName") ?: return null
        val storefront = urlStorefront(str("collectionViewUrl")) ?: defaultStorefront
        return AlbumInfo(
            collectionId = id,
            name = name,
            artistName = str("artistName") ?: "Unknown artist",
            artworkUrl = str("artworkUrl100")?.let(::upgradeArtwork),
            releaseDate = str("releaseDate"),
            storefront = storefront,
            collectionViewUrl = str("collectionViewUrl"),
            trackCount = number("trackCount"),
            primaryGenreName = str("primaryGenreName"),
        )
    }

    private fun urlStorefront(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val match = Regex("/([a-z]{2}(?:-[a-z]{2})?)(?:/album|/)", RegexOption.IGNORE_CASE)
            .find(url) ?: return null
        return match.groupValues[1].lowercase()
    }

    /** iTunes returns 100px art; the same template usually serves larger art. */
    private fun upgradeArtwork(url: String): String =
        if (url.contains("100x100bb")) url.replace("100x100bb", "600x600bb") else url
}
