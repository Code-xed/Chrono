package com.chrono.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Primary in-app FFT source backed by Media3's ChronoFftAudioProcessor.
 * Requires zero RECORD_AUDIO permissions for local playback.
 */
class Media3AudioProcessorFftSource : AudioFftSource {
    private val processor = ChronoFftAudioProcessor.shared
    override val fftFrame: StateFlow<AudioFftFrame> = processor.fftFrame

    private val _hasAudioPermission = MutableStateFlow(true)
    override val hasAudioPermission: StateFlow<Boolean> = _hasAudioPermission.asStateFlow()

    override fun attachToSession(audioSessionId: Int) = Unit

    override fun setEnabled(enabled: Boolean) {
        processor.isTapEnabled = enabled
    }

    override fun onPermissionUpdated(granted: Boolean) {
        _hasAudioPermission.value = true
    }

    override fun release() {
        processor.isTapEnabled = false
    }
}
