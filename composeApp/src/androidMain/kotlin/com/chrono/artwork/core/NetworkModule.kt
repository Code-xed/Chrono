@file:Suppress("unused")

package com.chrono.artwork.core

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal const val ARTWORK_TAG = "AppleArtwork"

/** Browser-like UA for the Apple Music page; harmless for APIs and the CDN. */
const val ARTWORK_USER_AGENT: String =
    "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36"

object AppleArtworkNetwork {
    /** Single shared client: connection pooling matters for the many small calls. */
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor(ArtworkLoggingInterceptor())
            .build()
    }
}

/** Lightweight logging interceptor; secrets are never written to logcat. */
internal class ArtworkLoggingInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val start = System.nanoTime()
        Log.d(ARTWORK_TAG, "→ ${request.method} ${redactUrl(request.url.toString())}")
        return try {
            val response = chain.proceed(request)
            val ms = (System.nanoTime() - start) / 1_000_000
            Log.d(ARTWORK_TAG, "← ${response.code} ${ms}ms ${redactUrl(request.url.toString())}")
            response
        } catch (e: IOException) {
            Log.w(ARTWORK_TAG, "✖ ${redactUrl(request.url.toString())}: ${e.message}")
            throw e
        }
    }

    private fun redactUrl(url: String): String =
        url.replace(Regex("([?&](?:token|media-user-token)=)[^&]+", RegexOption.IGNORE_CASE), "$1***")
}

/** Cancellable coroutine bridge for OkHttp's asynchronous API. */
internal suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { runCatching { cancel() } }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive && e !is CancellationException) {
                cont.resumeWithException(e)
            } else if (cont.isActive) {
                cont.resumeWithException(CancellationException(e.message))
            }
        }

        override fun onResponse(call: Call, response: Response) {
            if (cont.isActive) cont.resume(response) else response.close()
        }
    })
}

/** Fetch a UTF-8 document with consistent headers and error handling. */
internal suspend fun OkHttpClient.getText(
    url: String,
    headers: Map<String, String> = emptyMap(),
): String {
    val builder = Request.Builder()
        .url(url)
        .header("User-Agent", ARTWORK_USER_AGENT)
        .header("Accept-Language", "en-US,en;q=0.9")
    headers.forEach { (name, value) -> builder.header(name, value) }
    newCall(builder.build()).awaitResponse().use { response ->
        if (!response.isSuccessful) throw HttpException(response.code, url)
        return response.body?.string()
            ?: throw ArtworkException("Empty response body from $url")
    }
}
