package com.chrono.audio

import kotlinx.coroutines.flow.StateFlow

class AudioFftFrame(
    val magnitudes: FloatArray = FloatArray(1024),
    val sampleRate: Int = 44100,
    val isActive: Boolean = false,
    val onset: Float = 0f,
    val beatPhase: Float = 0f,
    val bpm: Float = 120f,
    val loudness: Float = 0f,
    val centroid: Float = 0f,
    val sequence: Long = 0L,
)

interface AudioFftSource {
    val fftFrame: StateFlow<AudioFftFrame>
    val hasAudioPermission: StateFlow<Boolean>

    fun attachToSession(audioSessionId: Int)
    fun setEnabled(enabled: Boolean)
    fun onPermissionUpdated(granted: Boolean)
    fun release()
}
