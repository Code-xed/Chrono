@file:Suppress("unused")

package com.chrono.artwork.core

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets

/**
 * Thin helpers around Android's built-in `org.json`.
 *
 * If the host app already uses Gson/Moshi/kotlinx.serialization, replace only
 * the few `JSONObject` calls in the id, token, metadata and HLS stages – no
 * other component depends on the concrete JSON implementation.
 */

internal fun JSONObject.str(name: String): String? =
    if (isNull(name)) null else optString(name).takeIf { it.isNotBlank() }

internal fun JSONObject.number(name: String): Int? =
    if (isNull(name)) null else {
        val value = opt(name)
        when (value) {
            is Number -> value.toInt()
            is String -> value.toIntOrNull()
            else -> null
        }
    }

internal fun JSONObject.long(name: String): Long? =
    if (isNull(name)) null else {
        val value = opt(name)
        when (value) {
            is Number -> value.toLong()
            is String -> value.toLongOrNull()
            else -> null
        }
    }

internal fun JSONObject.double(name: String): Double? =
    if (isNull(name)) null else {
        val value = opt(name)
        when (value) {
            is Number -> value.toDouble()
            is String -> value.toDoubleOrNull()
            else -> null
        }
    }

internal fun JSONObject.obj(name: String): JSONObject? =
    if (isNull(name)) null else optJSONObject(name)

internal fun JSONObject.array(name: String): JSONArray? =
    if (isNull(name)) null else optJSONArray(name)

/** Decode the payload segment of a JWT without verifying its signature. */
internal fun decodeJwtPayload(segment: String): JSONObject? = try {
    // JWT segments are unpadded; pad explicitly so this works on all API levels.
    val padded = segment + "=".repeat((4 - segment.length % 4) % 4)
    val bytes = Base64.decode(padded, Base64.URL_SAFE or Base64.NO_WRAP)
    JSONObject(String(bytes, StandardCharsets.UTF_8))
} catch (e: Exception) {
    null
}
