package com.chrono.artwork

import android.content.Context
import com.chrono.artwork.core.AppleArtworkNetwork
import com.chrono.artwork.core.ArtworkOrientation
import com.chrono.artwork.download.AnimatedArtworkCache
import com.chrono.artwork.download.AnimatedArtworkDownloader
import com.chrono.artwork.hls.HlsVariantResolver
import com.chrono.artwork.id.AppleMusicUrlParser
import com.chrono.artwork.id.ItunesAlbumResolver
import com.chrono.artwork.metadata.AnimatedArtworkMetadataRepository
import com.chrono.artwork.metadata.MetadataCache
import com.chrono.artwork.token.DeveloperTokenExtractor
import com.chrono.artwork.token.DeveloperTokenStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

class AndroidAnimatedArtworkService(
    context: Context,
) : AnimatedArtworkService {

    private val appContext = context.applicationContext
    private val itunes = ItunesAlbumResolver()
    private val tokenProvider = DeveloperTokenExtractor(store = DeveloperTokenStore(appContext))
    private val metadataRepo = AnimatedArtworkMetadataRepository(
        tokenProvider = tokenProvider,
        cache = MetadataCache(appContext),
    )
    private val hlsResolver = HlsVariantResolver()
    private val cache = AnimatedArtworkCache(appContext)
    private val downloader = AnimatedArtworkDownloader(AppleArtworkNetwork.client, cache)

    private val _status = MutableStateFlow(AnimatedArtworkStatus())
    override val status: StateFlow<AnimatedArtworkStatus> = _status.asStateFlow()

    override suspend fun fetchForTrack(artist: String, album: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            _status.value = AnimatedArtworkStatus(isFetching = true, message = "Searching Apple Music...")
            val queryArtist = artist.takeIf { it != "Unknown Artist" }.orEmpty()
            val queryAlbum = album.takeIf { it != "Unknown Album" }.orEmpty()
            val albums = itunes.search(artist = queryArtist, album = queryAlbum, storefront = "us")
            val match = albums.firstOrNull()
                ?: error("No matching album found for \"$queryAlbum\"")
            fetchAndCacheAlbum(match.storefront, match.collectionId, match.name)
        }.onFailure { err ->
            _status.value = AnimatedArtworkStatus(isFetching = false, error = err.message ?: "Lookup failed")
        }
    }

    override suspend fun fetchForAppleMusicUrl(urlOrId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            _status.value = AnimatedArtworkStatus(isFetching = true, message = "Parsing Apple Music URL...")
            val parsed = AppleMusicUrlParser.parse(urlOrId.trim())
            val album = itunes.lookup(parsed.albumId, parsed.storefront)
                ?: error("Album not found for id ${parsed.albumId}")
            fetchAndCacheAlbum(album.storefront, album.collectionId, album.name)
        }.onFailure { err ->
            _status.value = AnimatedArtworkStatus(isFetching = false, error = err.message ?: "Fetch failed")
        }
    }

    private suspend fun fetchAndCacheAlbum(storefront: String, albumId: String, title: String): String {
        _status.value = AnimatedArtworkStatus(isFetching = true, message = "Loading animated art for $title...")
        val metadata = metadataRepo.load(storefront, albumId)
        val editorial = metadata.forOrientation(ArtworkOrientation.PORTRAIT)
            ?: metadata.forOrientation(ArtworkOrientation.SQUARE)
            ?: metadata.videos.firstOrNull()
            ?: error("\"$title\" has no animated artwork on Apple Music")

        _status.value = AnimatedArtworkStatus(isFetching = true, message = "Resolving video stream...")
        val variants = hlsResolver.listVariants(editorial)
        val best = hlsResolver.pickDefault(variants)
            ?: error("No playable video variants found")
        val resolved = hlsResolver.resolve(editorial, best)

        val uri = if (resolved.downloadSupported) {
            _status.value = AnimatedArtworkStatus(isFetching = true, message = "Downloading loop video...")
            val req = AnimatedArtworkDownloader.requestFor(albumId, resolved)
            val file = downloader.download(req) { progress ->
                val pct = progress.fraction?.let { "${(it * 100).toInt()}%" } ?: "..."
                _status.value = AnimatedArtworkStatus(isFetching = true, message = "Downloading $pct")
            }
            file.toURI().toString()
        } else {
            resolved.playbackUrl
        }

        _status.value = AnimatedArtworkStatus(
            isFetching = false,
            message = "Loaded animated art: $title",
            resolvedVideoUri = uri
        )
        return uri
    }
}
