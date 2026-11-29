package com.chrono.artwork

import kotlinx.coroutines.flow.StateFlow

data class AnimatedArtworkStatus(
    val isFetching: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val resolvedVideoUri: String? = null,
)

interface AnimatedArtworkService {
    val status: StateFlow<AnimatedArtworkStatus>

    suspend fun fetchForTrack(artist: String, album: String): Result<String>
    suspend fun fetchForAppleMusicUrl(urlOrId: String): Result<String>
}
