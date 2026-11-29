package com.chrono.library

data class AudioTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val contentUri: String,
    val artworkUri: String? = null,
)

interface MusicLibraryRepository {
    suspend fun scanLocalAudio(): Result<List<AudioTrack>>
}
