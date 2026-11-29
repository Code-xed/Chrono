@file:Suppress("unused")

package com.chrono.artwork.token

import android.util.Log
import com.chrono.artwork.core.ARTWORK_TAG
import com.chrono.artwork.core.ARTWORK_USER_AGENT
import com.chrono.artwork.core.AppleArtworkNetwork
import com.chrono.artwork.core.TokenExtractionException
import com.chrono.artwork.core.decodeJwtPayload
import com.chrono.artwork.core.getText
import com.chrono.artwork.core.long
import com.chrono.artwork.core.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.net.URL

/**
 * Stage 2: obtain the short-lived developer JWT used by the AMP API.
 *
 * No browser, WebView, Node.js or scraping service is involved: fetch the
 * Apple Music web page, read its `<script src>` references, download the
 * referenced JS bundles over plain HTTP and look for JWT-shaped strings. The
 * token payload carries `exp`, so it is cached and refreshed before expiry.
 */
interface DeveloperTokenProvider {
    suspend fun getToken(forceRefresh: Boolean = false): String
}

class DeveloperTokenExtractor(
    private val client: OkHttpClient = AppleArtworkNetwork.client,
    private val store: DeveloperTokenStore,
    private val pageUrl: String = DEFAULT_PAGE_URL,
) : DeveloperTokenProvider {

    override suspend fun getToken(forceRefresh: Boolean): String = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            store.load()?.takeIf { it.isValid() }?.let { return@withContext it.token }
        }
        val fresh = extractFreshToken()
            ?: throw TokenExtractionException(
                "Could not find a valid Apple Music developer token in $pageUrl " +
                    "or its JavaScript bundles. Check the network connection and try again."
            )
        store.save(fresh)
        Log.i(ARTWORK_TAG, "Developer token cached (iss=${fresh.issuer ?: "?"}, exp=${fresh.expiresAtMs})")
        fresh.token
    }

    /** Returns null on any extraction failure so callers can degrade gracefully. */
    suspend fun extractFreshToken(): CachedToken? = withContext(Dispatchers.IO) {
        try {
            val html = client.getText(
                pageUrl,
                mapOf("Accept" to "text/html,application/xhtml+xml"),
            )
            val candidates = mutableListOf<CachedToken>()
            collectJwts(html).forEach { addValidToken(it, candidates) }

            val bundleUrls = scriptSources(html)
                .mapNotNull { resolve(pageUrl, it) }
                .filter(::isAppleHostedJs)
                .distinct()
                .take(MAX_BUNDLES)

            val gate = Semaphore(MAX_CONCURRENT_FETCHES)
            coroutineScope {
                bundleUrls.map { url ->
                    async(Dispatchers.IO) {
                        gate.withPermit {
                            try {
                                val js = client.getText(url)
                                collectJwts(js).forEach { addValidToken(it, candidates) }
                            } catch (e: Exception) {
                                Log.w(ARTWORK_TAG, "Skipping JS bundle $url: ${e.message}")
                            }
                        }
                    }
                }.forEach { it.await() }
            }

            synchronized(candidates) { candidates.bestToken() }
        } catch (e: Exception) {
            Log.w(ARTWORK_TAG, "Developer token extraction failed: ${e.message}")
            null
        }
    }

    private fun addValidToken(jwt: String, sink: MutableList<CachedToken>) {
        val parts = jwt.split('.')
        if (parts.size != 3) return
        val payload = decodeJwtPayload(parts[1]) ?: return
        val expSeconds = payload.long("exp") ?: return
        val expiresAt = expSeconds * 1000L
        if (expiresAt <= System.currentTimeMillis() + MIN_TOKEN_LIFETIME_MS) return
        synchronized(sink) { sink += CachedToken(jwt, expiresAt, payload.str("iss")) }
    }

    private fun List<CachedToken>.bestToken(): CachedToken? =
        maxWithOrNull(
            compareBy<CachedToken> { token ->
                val iss = token.issuer.orEmpty()
                when {
                    iss.contains("AMPWebPlay", true) -> 3
                    iss.contains("WebPlay", true) -> 2
                    iss.contains("Music", true) -> 1
                    else -> 0
                }
            }.thenBy { it.expiresAtMs }
        )

    private fun collectJwts(text: String): List<String> =
        JWT_RE.findAll(text).map { it.groupValues[1] }.toList()

    private fun scriptSources(html: String): List<String> =
        SCRIPT_SRC_RE.findAll(html).map { it.groupValues[1].trim() }.toList()

    private fun resolve(base: String, ref: String): String? = try {
        if (ref.startsWith("data:", true) || ref.startsWith("javascript:", true)) null
        else URL(URL(base), ref).toExternalForm()
    } catch (e: Exception) {
        null
    }

    private fun isAppleHostedJs(url: String): Boolean {
        val parsed = runCatching { URL(url) }.getOrNull() ?: return false
        if (parsed.host.equals("music.apple.com", true)) return true
        if (!parsed.host.endsWith(".apple.com", true)) return false
        return parsed.path.endsWith(".js", true)
    }

    private companion object {
        const val DEFAULT_PAGE_URL = "https://music.apple.com/us/browse"
        const val MAX_BUNDLES = 6
        const val MAX_CONCURRENT_FETCHES = 3
        const val MIN_TOKEN_LIFETIME_MS = 60 * 1000L

        val JWT_RE = Regex(
            "(?<![A-Za-z0-9_-])(eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+)(?![A-Za-z0-9_-])"
        )
        val SCRIPT_SRC_RE = Regex(
            """<script\b[^>]*?\bsrc\s*=\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE,
        )
    }
}
