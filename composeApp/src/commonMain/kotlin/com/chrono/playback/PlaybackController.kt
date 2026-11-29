package com.chrono.playback

import com.chrono.library.AudioTrack
import kotlinx.coroutines.flow.StateFlow

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

data class PlaybackState(
    val currentTrack: AudioTrack? = null,
    val queue: List<AudioTrack> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val volume: Float = 0.85f,
    val isMuted: Boolean = false,
    val audioSessionId: Int = 0,
    val errorMessage: String? = null,
)

interface PlaybackController {
    val state: StateFlow<PlaybackState>

    fun playTracks(tracks: List<AudioTrack>, startIndex: Int = 0)
    fun togglePlayPause()
    fun play()
    fun pause()
    fun stop()
    fun next()
    fun previous()
    fun seekTo(positionMs: Long)
    fun toggleShuffle()
    fun cycleRepeatMode()
    fun setVolume(volume: Float)
    fun setMuted(muted: Boolean)
    fun addToQueue(track: AudioTrack)
    fun removeFromQueue(index: Int)
    fun moveQueueItem(fromIndex: Int, toIndex: Int)
    fun release()
}
