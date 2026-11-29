@file:Suppress("unused")

package com.chrono.artwork.token

import android.content.Context

/** A token plus the expiry decoded from its JWT payload (epoch millis). */
data class CachedToken(
    val token: String,
    val expiresAtMs: Long,
    val issuer: String? = null,
) {
    fun isValid(nowMs: Long = System.currentTimeMillis(), refreshMarginMs: Long = 60 * 60 * 1000L): Boolean =
        expiresAtMs - refreshMarginMs > nowMs
}

/** SharedPreferences-backed cache; no database or extra dependency needed. */
class DeveloperTokenStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("apple_artwork_token", Context.MODE_PRIVATE)

    fun load(): CachedToken? {
        val token = prefs.getString(KEY_TOKEN, null) ?: return null
        val exp = prefs.getLong(KEY_EXPIRES, 0L)
        if (exp <= 0L) return null
        return CachedToken(token, exp, prefs.getString(KEY_ISSUER, null))
    }

    fun save(token: CachedToken) {
        prefs.edit()
            .putString(KEY_TOKEN, token.token)
            .putLong(KEY_EXPIRES, token.expiresAtMs)
            .putString(KEY_ISSUER, token.issuer)
            .apply()
    }

    fun clear() = prefs.edit().clear().apply()

    private companion object {
        const val KEY_TOKEN = "token"
        const val KEY_EXPIRES = "expires_at_ms"
        const val KEY_ISSUER = "issuer"
    }
}
