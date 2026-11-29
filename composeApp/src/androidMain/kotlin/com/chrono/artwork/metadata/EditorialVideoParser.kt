@file:Suppress("unused")

package com.chrono.artwork.metadata

import com.chrono.artwork.core.ArtworkOrientation
import com.chrono.artwork.core.ArtworkMetadataException
import com.chrono.artwork.core.EditorialVideo
import com.chrono.artwork.core.obj
import com.chrono.artwork.core.str
import com.chrono.artwork.core.number
import org.json.JSONArray
import org.json.JSONObject

/**
 * Stage 3 parser: read `attributes.editorialVideo` from an AMP catalog album.
 *
 * Apple currently uses four keys. The two required ones take priority; the
 * aliases are kept as fallbacks in case a storefront only exposes those.
 */
object EditorialVideoParser {
    private data class Key(val name: String, val orientation: ArtworkOrientation, val priority: Int)

    private val KEYS = listOf(
        Key("motionDetailSquare", ArtworkOrientation.SQUARE, 0),
        Key("motionDetailTall", ArtworkOrientation.PORTRAIT, 0),
        Key("motionSquareVideo1x1", ArtworkOrientation.SQUARE, 1),
        Key("motionTallVideo3x4", ArtworkOrientation.PORTRAIT, 1),
    )

    fun parse(response: String): List<EditorialVideo> {
        val root = try {
            JSONObject(response)
        } catch (e: Exception) {
            throw ArtworkMetadataException("AMP response is not JSON: ${e.message}", e)
        }

        val errors = root.optJSONArray("errors")
        if (errors != null && errors.length() > 0) {
            val detail = errors.optJSONObject(0)?.optString("detail").orEmpty()
            throw ArtworkMetadataException("Apple Music API error: $detail")
        }

        val data: JSONArray = root.optJSONArray("data")
            ?: throw ArtworkMetadataException("AMP response has no data array")
        val album = data.optJSONObject(0)
            ?: throw ArtworkMetadataException("AMP response contained no album")
        val attributes = album.obj("attributes") ?: JSONObject()
        val editorial = attributes.obj("editorialVideo") ?: return emptyList()

        val found = mutableMapOf<ArtworkOrientation, EditorialVideo>()
        // Primary keys first so aliases cannot overwrite them.
        for (key in KEYS.sortedBy { it.priority }) {
            val entry = editorial.obj(key.name) ?: continue
            val url = entry.readVideoUrl() ?: continue
            val orientation = key.orientation
            if (found.containsKey(orientation)) continue
            val frame = entry.obj("previewFrame")
            found[orientation] = EditorialVideo(
                orientation = orientation,
                metadataKey = key.name,
                hlsUrl = url,
                previewFrameUrl = frame?.str("url"),
                previewWidth = frame?.number("width"),
                previewHeight = frame?.number("height"),
            )
        }
        return ArtworkOrientation.values().mapNotNull { found[it] }
    }

    /** `video` is usually a string, but be defensive about object/array forms. */
    private fun JSONObject.readVideoUrl(): String? {
        str("video")?.let { if (isPlayableUrl(it)) return it }
        val nested = obj("video")
        if (nested != null) {
            for (name in arrayOf("url", "href", "hls", "master", "src")) {
                nested.str(name)?.let { if (isPlayableUrl(it)) return it }
            }
        }
        val array = optJSONArray("video")
        if (array != null) {
            for (i in 0 until array.length()) {
                val item = array.opt(i)
                val candidate = when (item) {
                    is String -> item
                    is JSONObject -> listOf("url", "href", "hls", "src").firstNotNullOfOrNull(item::str)
                    else -> null
                }
                if (candidate != null && isPlayableUrl(candidate)) return candidate
            }
        }
        return null
    }

    private fun isPlayableUrl(value: String): Boolean =
        value.startsWith("https://", true) || value.startsWith("http://", true)
}
