package com.chrono.audio

import kotlinx.coroutines.flow.StateFlow

data class AudioFftFrame(
    val magnitudes: FloatArray = FloatArray(512),
    val sampleRate: Int = 44100,
    val isActive: Boolean = false,
)

interface AudioFftSource {
    val fftFrame: StateFlow<AudioFftFrame>
    val hasAudioPermission: StateFlow<Boolean>

    fun attachToSession(audioSessionId: Int)
    fun setEnabled(enabled: Boolean)
    fun onPermissionUpdated(granted: Boolean)
    fun release()
}
