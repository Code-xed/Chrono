@file:Suppress("unused")

package com.chrono.artwork.core

/** Base type so callers can handle every pipeline failure in one branch. */
open class ArtworkException(message: String, cause: Throwable? = null) : Exception(message, cause)

class InvalidAlbumUrlException(input: String) :
    ArtworkException("Not an Apple Music album URL or id: $input")

class TokenExtractionException(message: String, cause: Throwable? = null) :
    ArtworkException(message, cause)

class AlbumSearchException(message: String, cause: Throwable? = null) :
    ArtworkException(message, cause)

class ArtworkMetadataException(message: String, cause: Throwable? = null) :
    ArtworkException(message, cause)

class HlsPlaylistException(message: String, cause: Throwable? = null) :
    ArtworkException(message, cause)

class NoMp4VariantException(message: String) : ArtworkException(message)

class ArtworkDownloadException(message: String, cause: Throwable? = null) :
    ArtworkException(message, cause)

class HttpException(val code: Int, val url: String) :
    ArtworkException("HTTP $code while requesting $url")
