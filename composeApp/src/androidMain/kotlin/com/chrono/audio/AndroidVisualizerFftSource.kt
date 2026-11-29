package com.chrono.audio

import android.media.audiofx.Visualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.hypot
import kotlin.math.log10

/**
 * Real-time FFT capture backed by Android's hardware audiofx.Visualizer attached to Media3's audioSessionId.
 */
class AndroidVisualizerFftSource : AudioFftSource {
    private val _fftFrame = MutableStateFlow(AudioFftFrame())
    override val fftFrame: StateFlow<AudioFftFrame> = _fftFrame.asStateFlow()

    private val _hasAudioPermission = MutableStateFlow(false)
    override val hasAudioPermission: StateFlow<Boolean> = _hasAudioPermission.asStateFlow()

    private var visualizer: Visualizer? = null
    private var attachedSessionId: Int = 0
    private var isEnabled: Boolean = false
    private val magnitudesBuffer = FloatArray(512)

    override fun onPermissionUpdated(granted: Boolean) {
        _hasAudioPermission.value = granted
        if (granted && attachedSessionId != 0) {
            attachToSession(attachedSessionId)
        } else if (!granted) {
            releaseVisualizerOnly()
        }
    }

    override fun attachToSession(audioSessionId: Int) {
        if (audioSessionId == 0) return
        attachedSessionId = audioSessionId
        if (!_hasAudioPermission.value) return

        releaseVisualizerOnly()
        runCatching {
            val maxCapture = Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024)
            val vis = Visualizer(audioSessionId).apply {
                captureSize = maxCapture
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            visualizer: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int,
                        ) = Unit

                        override fun onFftDataCapture(
                            visualizer: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int,
                        ) {
                            if (fft == null || fft.size < 4) return
                            processFftBytes(fft, samplingRate / 1000)
                        }
                    },
                    Visualizer.getMaxCaptureRate(),
                    false,
                    true
                )
                enabled = isEnabled
            }
            visualizer = vis
        }
    }

    override fun setEnabled(enabled: Boolean) {
        isEnabled = enabled
        runCatching {
            visualizer?.enabled = enabled && _hasAudioPermission.value
        }
        if (!enabled) {
            _fftFrame.value = AudioFftFrame(
                magnitudes = FloatArray(512),
                sampleRate = _fftFrame.value.sampleRate,
                isActive = false
            )
        }
    }

    private fun processFftBytes(fft: ByteArray, sampleRateHz: Int) {
        val bins = (fft.size / 2).coerceAtMost(magnitudesBuffer.size)
        // DC component
        val dc = fft[0].toInt().toFloat()
        magnitudesBuffer[0] = (kotlin.math.abs(dc) / 128f).coerceIn(0f, 1f)

        for (k in 1 until bins) {
            val re = fft[k * 2].toFloat()
            val im = fft[k * 2 + 1].toFloat()
            val mag = hypot(re, im)
            // Log-compressed normalization matching WebAudio AnalyserNode byte spectrum feel
            val dbNorm = if (mag > 0.5f) (log10(mag + 1f) / 2.25f) else 0f
            magnitudesBuffer[k] = dbNorm.coerceIn(0f, 1f)
        }
        for (k in bins until magnitudesBuffer.size) {
            magnitudesBuffer[k] = 0f
        }

        _fftFrame.value = AudioFftFrame(
            magnitudes = magnitudesBuffer.copyOf(),
            sampleRate = sampleRateHz.coerceIn(22050, 96000),
            isActive = isEnabled
        )
    }

    private fun releaseVisualizerOnly() {
        runCatching {
            visualizer?.enabled = false
            visualizer?.release()
        }
        visualizer = null
    }

    override fun release() {
        releaseVisualizerOnly()
        attachedSessionId = 0
    }
}
