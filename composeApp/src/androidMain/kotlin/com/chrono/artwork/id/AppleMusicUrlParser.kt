@file:Suppress("unused")

package com.chrono.artwork.id

import com.chrono.artwork.core.AlbumRef
import com.chrono.artwork.core.InvalidAlbumUrlException

/**
 * Stage 1a: pull `collectionId` and storefront out of a share URL.
 *
 * Handles the common Apple Music / iTunes shapes:
 *  - https://music.apple.com/us/album/after-hours/1499385848
 *  - https://music.apple.com/gb/album/foo/id1505683624?i=1505683624
 *  - https://itunes.apple.com/jp/album/foo/1234567890?ls=1
 *  - https://music.apple.com/us/album/1499385848
 *  - a bare collection id (defaults to the `us` storefront)
 */
object AppleMusicUrlParser {
    private val HOST = Regex("(?:music|itunes)\\.apple\\.com", RegexOption.IGNORE_CASE)
    private val STOREFRONT = Regex("/([a-z]{2}(?:-[a-z]{2})?)(?:/|$)", RegexOption.IGNORE_CASE)
    private val ALBUM_ID = Regex("/(?:id)?(\\d{6,})(?=/|\\?|#|$)")
    private val BARE_ID = Regex("^\\s*(?:id)?(\\d{6,})\\s*$", RegexOption.IGNORE_CASE)
    private val DEFAULT_STOREFRONT = "us"

    fun parse(input: String): AlbumRef {
        val trimmed = input.trim()
        val match = HOST.find(trimmed)
            ?: BARE_ID.find(trimmed)?.let {
                return AlbumRef(it.groupValues[1], DEFAULT_STOREFRONT, input)
            }
            ?: throw InvalidAlbumUrlException(input)

        val afterHost = trimmed.substring(match.range.last + 1)
        if (!afterHost.contains("/album/", ignoreCase = true)) {
            throw InvalidAlbumUrlException(input)
        }

        // The album id is the last long numeric path segment; slugs may
        // contain digits ("1989", "10039", ...) so never take the first one.
        val id = ALBUM_ID.findAll(afterHost).lastOrNull()?.groupValues?.get(1)
            ?: throw InvalidAlbumUrlException(input)

        val storefront = STOREFRONT.find(afterHost)?.groupValues?.get(1)
            ?.lowercase()
            ?: DEFAULT_STOREFRONT

        return AlbumRef(id, storefront, input)
    }

    fun parseOrNull(input: String): AlbumRef? = try {
        parse(input)
    } catch (e: InvalidAlbumUrlException) {
        null
    }
}
