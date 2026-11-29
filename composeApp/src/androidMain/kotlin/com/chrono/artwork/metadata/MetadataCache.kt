@file:Suppress("unused")

package com.chrono.artwork.metadata

import android.content.Context
import org.json.JSONObject

/** Small JSON cache for AMP responses, keyed by storefront + album id. */
class MetadataCache(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("apple_artwork_metadata", Context.MODE_PRIVATE)

    fun load(storefront: String, albumId: String, maxAgeMs: Long = DEFAULT_TTL_MS): String? {
        val key = key(storefront, albumId)
        val raw = prefs.getString(key, null) ?: return null
        val envelope = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val fetched = envelope.optLong("fetchedAt", 0L)
        if (fetched <= 0L || System.currentTimeMillis() - fetched > maxAgeMs) return null
        return envelope.optString("response", null)?.takeIf { it.isNotBlank() }
    }

    fun save(storefront: String, albumId: String, response: String) {
        val envelope = JSONObject()
            .put("fetchedAt", System.currentTimeMillis())
            .put("response", response)
        prefs.edit().putString(key(storefront, albumId), envelope.toString()).apply()
    }

    fun clear(storefront: String, albumId: String) =
        prefs.edit().remove(key(storefront, albumId)).apply()

    private fun key(storefront: String, albumId: String) = "${storefront.lowercase()}:$albumId"

    companion object {
        const val DEFAULT_TTL_MS = 24L * 60 * 60 * 1000
    }
}
