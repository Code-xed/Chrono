package com.chrono.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.chrono.library.AudioTrack
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AndroidMedia3PlaybackController(
    context: Context,
) : PlaybackController {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var positionPollJob: Job? = null
    private var currentQueue: MutableList<AudioTrack> = mutableListOf()

    init {
        val token = SessionToken(
            appContext,
            ComponentName(appContext, ChronoPlaybackService::class.java)
        )
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    val mc = future.get()
                    controller = mc
                    attachListener(mc)
                    syncFromController(mc)
                }.onFailure { err ->
                    _state.update { it.copy(errorMessage = err.message) }
                }
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    private fun attachListener(mc: MediaController) {
        mc.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
                if (isPlaying) startPositionPolling() else stopPositionPolling()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                syncFromController(mc)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                syncFromController(mc)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                _state.update {
                    it.copy(
                        repeatMode = when (repeatMode) {
                            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                            else -> RepeatMode.OFF
                        }
                    )
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                _state.update { it.copy(errorMessage = error.message ?: "Playback error") }
            }
        })

        val sessionId = mc.sessionExtras.getInt(ChronoPlaybackService.EXTRA_AUDIO_SESSION_ID, 0)
        if (sessionId != 0) {
            _state.update { it.copy(audioSessionId = sessionId) }
        }
    }

    private fun syncFromController(mc: MediaController) {
        val idx = mc.currentMediaItemIndex
        val track = currentQueue.getOrNull(idx)
        val sessionId = mc.sessionExtras.getInt(ChronoPlaybackService.EXTRA_AUDIO_SESSION_ID, 0)
        _state.update {
            it.copy(
                currentTrack = track ?: it.currentTrack,
                queue = currentQueue.toList(),
                currentIndex = idx,
                isPlaying = mc.isPlaying,
                positionMs = mc.currentPosition.coerceAtLeast(0L),
                durationMs = mc.duration.takeIf { d -> d > 0L } ?: track?.durationMs ?: 0L,
                shuffleEnabled = mc.shuffleModeEnabled,
                audioSessionId = if (sessionId != 0) sessionId else it.audioSessionId,
                errorMessage = null,
            )
        }
    }

    private fun startPositionPolling() {
        if (positionPollJob?.isActive == true) return
        positionPollJob = scope.launch {
            while (isActive) {
                controller?.let { mc ->
                    val sessionId = mc.sessionExtras.getInt(ChronoPlaybackService.EXTRA_AUDIO_SESSION_ID, 0)
                    _state.update {
                        it.copy(
                            positionMs = mc.currentPosition.coerceAtLeast(0L),
                            durationMs = mc.duration.takeIf { d -> d > 0L } ?: it.durationMs,
                            audioSessionId = if (sessionId != 0) sessionId else it.audioSessionId,
                        )
                    }
                }
                delay(200L)
            }
        }
    }

    private fun stopPositionPolling() {
        positionPollJob?.cancel()
        positionPollJob = null
    }

    private fun AudioTrack.toMediaItem(): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(artworkUri?.let(Uri::parse))
            .build()
        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(contentUri)
            .setMediaMetadata(metadata)
            .build()
    }

    override fun playTracks(tracks: List<AudioTrack>, startIndex: Int) {
        if (tracks.isEmpty()) return
        currentQueue = tracks.toMutableList()
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        val mc = controller ?: return
        mc.setMediaItems(tracks.map { it.toMediaItem() }, safeIdx, 0L)
        mc.prepare()
        mc.play()
        syncFromController(mc)
    }

    override fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) mc.pause() else mc.play()
    }

    override fun play() {
        controller?.play()
    }

    override fun pause() {
        controller?.pause()
    }

    override fun stop() {
        controller?.stop()
        _state.update { it.copy(isPlaying = false, positionMs = 0L) }
    }

    override fun next() {
        controller?.seekToNextMediaItem()
    }

    override fun previous() {
        controller?.seekToPreviousMediaItem()
    }

    override fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    override fun toggleShuffle() {
        val mc = controller ?: return
        mc.shuffleModeEnabled = !mc.shuffleModeEnabled
    }

    override fun cycleRepeatMode() {
        val mc = controller ?: return
        mc.repeatMode = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    override fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _state.update { it.copy(volume = clamped) }
        if (!_state.value.isMuted) {
            controller?.volume = clamped
        }
    }

    override fun setMuted(muted: Boolean) {
        _state.update { it.copy(isMuted = muted) }
        controller?.volume = if (muted) 0f else _state.value.volume
    }

    override fun addToQueue(track: AudioTrack) {
        currentQueue.add(track)
        controller?.addMediaItem(track.toMediaItem())
        _state.update { it.copy(queue = currentQueue.toList()) }
    }

    override fun removeFromQueue(index: Int) {
        if (index !in currentQueue.indices) return
        currentQueue.removeAt(index)
        controller?.removeMediaItem(index)
        _state.update { it.copy(queue = currentQueue.toList()) }
    }

    override fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        if (fromIndex !in currentQueue.indices || toIndex !in currentQueue.indices) return
        val item = currentQueue.removeAt(fromIndex)
        currentQueue.add(toIndex, item)
        controller?.moveMediaItem(fromIndex, toIndex)
        _state.update { it.copy(queue = currentQueue.toList()) }
    }

    override fun release() {
        stopPositionPolling()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
    }
}
