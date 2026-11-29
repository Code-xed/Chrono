package com.chrono.visualizer.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.chrono.audio.AudioFftFrame
import com.chrono.visualizer.model.BackdropEffectMode
import com.chrono.visualizer.model.BackdropScaleMode
import com.chrono.visualizer.model.BackdropType
import com.chrono.visualizer.model.EmblemStyle
import com.chrono.visualizer.model.ModCurve
import com.chrono.visualizer.model.ModSource
import com.chrono.visualizer.model.ModTarget
import com.chrono.visualizer.model.ParticleColorMode
import com.chrono.visualizer.model.ParticleEmitter
import com.chrono.visualizer.model.ParticleShape
import com.chrono.visualizer.model.RenderMode
import com.chrono.visualizer.model.SpatialRouting
import com.chrono.visualizer.model.VisualizerConfig
import com.chrono.visualizer.model.VisualizerConfig.Companion.MAX_LAYERS
import com.chrono.visualizer.model.VisualizerConfig.Companion.MAX_PARTICLES
import com.chrono.visualizer.model.VisualizerConfig.Companion.RING_POINTS
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * High-performance native Compose DrawScope visualizer engine.
 * Preallocates all spectrum, particle, and path buffers to avoid per-frame allocations.
 */
class VisualizerEngine {
    companion object {
        private const val FFT_BINS = 512
        private const val TWO_PI = (PI * 2.0).toFloat()
        private const val HALF_PI = (PI * 0.5).toFloat()
        private const val MAX_SHOCKWAVES = 8
    }

    // Audio & EQ LUT state
    private val eqLut = FloatArray(FFT_BINS) { 1f }
    private var lastEqSignature = ""

    // 5-band energy & transient flux: [sub, bass, lowMid, highMid, highs]
    val bands = FloatArray(5)
    private val flux = FloatArray(5)

    // Preallocated spectrum buffers
    private val targetSpectrum = FloatArray(RING_POINTS)
    private val smoothScratch = FloatArray(RING_POINTS)
    private val layerBuffers = Array(MAX_LAYERS) { FloatArray(RING_POINTS) }

    // Preallocated geometry ring points
    private val outerX = FloatArray(RING_POINTS)
    private val outerY = FloatArray(RING_POINTS)
    private val innerX = FloatArray(RING_POINTS)
    private val innerY = FloatArray(RING_POINTS)

    // Reusable Compose Paths (zero per-frame Path allocations)
    private val primaryPath = Path()
    private val secondaryPath = Path()
    private val emblemClipPath = Path()
    private val shapePath = Path()

    // Preallocated particle pool
    private class Particle {
        var x = 0f
        var y = 0f
        var prevX = 0f
        var prevY = 0f
        var z = 1f
        var vx = 0f
        var vy = 0f
        var vz = 0f
        var size = 4f
        var age = 0f
        var life = 2f
        var angle = 0f
        var spinSpeed = 0f
        var colorIdx = 0
        var hue = 0f
        var active = false
    }

    private val particles = Array(MAX_PARTICLES) { Particle() }

    // Preallocated shockwave pool
    private class Shockwave {
        var radius = 0f
        var alpha = 0f
        var colorIdx = 0
        var active = false
    }

    private val shockwaves = Array(MAX_SHOCKWAVES) { Shockwave() }

    // Procedural starfield for NCS / Twilight backdrops
    private val starsX = FloatArray(140) { Random.nextFloat() }
    private val starsY = FloatArray(140) { Random.nextFloat() }
    private val starsSize = FloatArray(140) { 0.8f + Random.nextFloat() * 1.8f }
    private val starsPhase = FloatArray(140) { Random.nextFloat() * TWO_PI }

    // Temporal animation state
    private var time = 0f
    private var rotation = 0f
    private var shakeX = 0f
    private var shakeY = 0f
    private var aberration = 0f
    private var shockwaveCooldown = 0f
    private var flashCooldown = 0f
    private var lastDt = 0.016f

    // Zero-allocation Modulation Matrix target offsets
    private val modOffsets = FloatArray(ModTarget.entries.size)

    // Cached Brushes to avoid per-frame gradient allocations
    private var cachedBgW = -1f
    private var cachedBgH = -1f
    private var cachedBgType: BackdropType? = null
    private var cachedBgBrush: Brush? = null
    private var cachedVignetteAlpha = -1f
    private var cachedVignetteBrush: Brush? = null

    private val twilightBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF040712), Color(0xFF0A142E), Color(0xFF140B29), Color(0xFF03050C))
    )
    private val cyberBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF070314), Color(0xFF1E0836), Color(0xFF0A1F38))
    )

    init {
        for (i in 0 until MAX_PARTICLES) {
            respawnParticle(i, randomStart = true)
        }
    }

    private fun rebuildEqLutIfNeeded(cfg: VisualizerConfig, sampleRate: Int) {
        val sig = cfg.parametricEQ.joinToString("|") {
            "${it.freq}:${it.gain}:${it.q}:${it.enabled}"
        } + ":$sampleRate"
        if (sig == lastEqSignature) return
        lastEqSignature = sig

        val binHz = sampleRate.toFloat() / (FFT_BINS * 2f)
        for (i in 0 until FFT_BINS) {
            eqLut[i] = VisualizerMath.evalParametricEQ(i * binHz, cfg.parametricEQ)
        }
    }

    private fun evaluateModulation(cfg: VisualizerConfig, frame: AudioFftFrame?) {
        modOffsets.fill(0f)
        val routes = cfg.modulationRoutes
        if (routes.isEmpty()) return

        val lfoSine = 0.5f + 0.5f * sin(time * 2.1f)
        val triPhase = (time * 0.45f) % 1f
        val lfoTri = if (triPhase < 0.5f) triPhase * 2f else (1f - triPhase) * 2f

        for (i in routes.indices) {
            val r = routes[i]
            if (!r.enabled) continue
            var raw = when (r.source) {
                ModSource.SUB -> bands[0]
                ModSource.BASS -> bands[1]
                ModSource.LOW_MID -> bands[2]
                ModSource.HIGH_MID -> bands[3]
                ModSource.HIGHS -> bands[4]
                ModSource.ONSET -> frame?.onset ?: flux[1]
                ModSource.BEAT_PHASE -> frame?.beatPhase ?: 0f
                ModSource.LOUDNESS -> frame?.loudness ?: bands[1]
                ModSource.CENTROID -> frame?.centroid ?: 0.5f
                ModSource.LFO_SINE -> lfoSine
                ModSource.LFO_TRI -> lfoTri
            }.coerceIn(0f, 1.5f)

            if (r.invert) raw = (1f - raw).coerceIn(0f, 1.5f)
            val shaped = when (r.curve) {
                ModCurve.LINEAR -> raw
                ModCurve.EXP -> raw * raw
                ModCurve.LOG -> ln(1f + raw * 3f) / ln(4f)
                ModCurve.S_CURVE -> {
                    val t = raw.coerceIn(0f, 1f)
                    t * t * (3f - 2f * t)
                }
            }
            modOffsets[r.target.ordinal] += shaped * r.amount + r.offset
        }
    }

    fun stepFrame(
        cfg: VisualizerConfig,
        fftFrame: AudioFftFrame?,
        dtSeconds: Float,
    ) {
        val dt = dtSeconds.coerceIn(0.001f, 0.05f)
        lastDt = dt
        time += dt
        shockwaveCooldown = max(0f, shockwaveCooldown - dt)
        flashCooldown = max(0f, flashCooldown - dt)

        val fft = fftFrame?.magnitudes
        val isAudioLive = fftFrame?.isActive == true
        val sampleRate = fftFrame?.sampleRate ?: 44100

        rebuildEqLutIfNeeded(cfg, sampleRate)
        analyzeAudio(cfg, fft, isAudioLive, sampleRate)
        evaluateModulation(cfg, fftFrame)
        computeSpectrum(cfg, fft, isAudioLive, sampleRate)

        val bass = bands[1]
        val sub = bands[0]
        val lowMidFlux = flux[2]
        val bassFlux = flux[1]

        // Rotation (disabled when reduceMotion is active)
        if (!cfg.reduceMotion) {
            val rotBoost = cfg.autoRotate + bass * cfg.bassRotateBoost + modOffsets[ModTarget.ROTATION.ordinal]
            rotation += rotBoost * dt
        }

        // Camera Shake & Chromatic Aberration transients
        val hitStrength = max(bassFlux, flux[0])
        if (!cfg.reduceMotion && hitStrength > 0.22f) {
            val impulse = hitStrength * cfg.shakeIntensity * (if (cfg.safetyLimiterEnabled) 7f else 14f)
            shakeX = (Random.nextFloat() - 0.5f) * impulse
            shakeY = (Random.nextFloat() - 0.5f) * impulse
        } else {
            shakeX *= 0.82f
            shakeY *= 0.82f
        }

        val chromaDrive = (lowMidFlux + bassFlux) * 1.4f + max(0f, bass - 0.35f) * 0.65f + max(0f, modOffsets[ModTarget.CHROMA.ordinal])
        if (chromaDrive > 0.12f) {
            aberration = max(aberration, chromaDrive.coerceAtMost(2.5f))
        } else {
            aberration *= 0.86f
        }

        // Shockwave spawn on heavy sub/bass transient (capped <= 3/sec under safetyLimiterEnabled)
        val minShockCooldown = if (cfg.safetyLimiterEnabled) 0.34f else 0.24f
        if (cfg.shockwaves && !cfg.reduceMotion && shockwaveCooldown <= 0f && (bassFlux > 0.32f || sub > 1.05f)) {
            spawnShockwave()
            shockwaveCooldown = minShockCooldown
        }
    }

    fun drawBackdrop(
        scope: DrawScope,
        cfg: VisualizerConfig,
        centerArtwork: ImageBitmap?,
        customBackdrop: ImageBitmap?,
    ) {
        val w = scope.size.width
        val h = scope.size.height
        val cx = w * 0.5f + shakeX
        val cy = h * 0.5f + shakeY
        with(scope) {
            renderBackground(cfg, w, h, cx, cy, centerArtwork, customBackdrop)
        }
    }

    fun drawForeground(
        scope: DrawScope,
        cfg: VisualizerConfig,
        centerArtwork: ImageBitmap?,
        maxParticleCap: Int = MAX_PARTICLES,
    ) {
        val w = scope.size.width
        val h = scope.size.height
        val minDim = min(w, h)
        val cx = w * 0.5f + shakeX
        val cy = h * 0.5f + shakeY
        val bass = bands[1]
        val sub = bands[0]

        val modRadius = (cfg.baseRadiusPct + modOffsets[ModTarget.RADIUS.ordinal] * 0.1f).coerceIn(0.08f, 0.45f)
        val modZoom = max(0f, cfg.bassZoom + modOffsets[ModTarget.ZOOM.ordinal])
        val baseRadius = minDim * modRadius
        val dynamicRadius = baseRadius * (1f + bass * modZoom * 0.16f + sub * modZoom * 0.08f)

        with(scope) {
            updateAndRenderParticles(cfg, lastDt, w, h, cx, cy, dynamicRadius, maxParticleCap)
            updateAndRenderShockwaves(cfg, lastDt, cx, cy, baseRadius)
            renderSpectrum(cfg, cx, cy, baseRadius, dynamicRadius)
            renderCenterEmblem(cfg, cx, cy, dynamicRadius, centerArtwork)
        }
    }

    fun stepAndDraw(
        scope: DrawScope,
        cfg: VisualizerConfig,
        fftMagnitudes: FloatArray?,
        isAudioLive: Boolean,
        sampleRate: Int,
        dtSeconds: Float,
        centerArtwork: ImageBitmap?,
        customBackdrop: ImageBitmap?,
    ) {
        stepFrame(
            cfg = cfg,
            fftFrame = if (fftMagnitudes != null) AudioFftFrame(fftMagnitudes, sampleRate, isAudioLive) else null,
            dtSeconds = dtSeconds
        )
        drawBackdrop(scope, cfg, centerArtwork, customBackdrop)
        drawForeground(scope, cfg, centerArtwork)
    }

    private fun analyzeAudio(
        cfg: VisualizerConfig,
        fft: FloatArray?,
        isLive: Boolean,
        sampleRate: Int,
    ) {
        val eqBands = cfg.parametricEQ.ifEmpty { VisualizerConfig.DEFAULT_PARAMETRIC_EQ }

        if (isLive && fft != null && fft.isNotEmpty()) {
            val binHz = sampleRate.toFloat() / (fft.size * 2f)
            for (idx in 0 until 5) {
                val band = eqBands[idx]
                val valBand = if (!band.enabled) {
                    0f
                } else {
                    val halfOct = max(0.15f, 0.65f / max(0.4f, band.q))
                    val minHz = band.freq / 2f.pow(halfOct)
                    val maxHz = band.freq * 2f.pow(halfOct)
                    val i0 = max(1, floor(minHz / binHz).toInt())
                    val i1 = min(fft.size - 1, max(i0, ceil(maxHz / binHz).toInt()))
                    var sum = 0f
                    var peak = 0f
                    for (i in i0..i1) {
                        val v = fft[i].coerceIn(0f, 1f)
                        sum += v
                        if (v > peak) peak = v
                    }
                    val combined = (sum / (i1 - i0 + 1)) * 0.58f + peak * 0.42f
                    min(1.65f, combined.pow(cfg.punchExponent) * band.gain)
                }

                val prev = bands[idx]
                val delta = max(0f, valBand - prev)
                flux[idx] = max(flux[idx] * 0.78f, delta * 2.4f)
                val rate = if (valBand > prev) cfg.attackSpeed else cfg.decaySpeed
                bands[idx] = prev + (valBand - prev) * rate
            }
        } else {
            val idle0 = 0.08f + sin(time * 1.9f) * 0.04f
            val idle1 = 0.10f + sin(time * 2.4f + 0.6f) * 0.05f
            val idle2 = 0.07f + cos(time * 2.9f) * 0.04f
            val idle3 = 0.08f + sin(time * 3.5f + 1.2f) * 0.04f
            val idle4 = 0.06f + cos(time * 4.2f) * 0.03f
            val idles = floatArrayOf(idle0, idle1, idle2, idle3, idle4)
            for (idx in 0 until 5) {
                bands[idx] = bands[idx] * 0.9f + idles[idx] * 0.1f
                flux[idx] *= 0.82f
            }
        }
    }

    private fun computeSpectrum(
        cfg: VisualizerConfig,
        fft: FloatArray?,
        isLive: Boolean,
        sampleRate: Int,
    ) {
        val sym = cfg.symmetry.coerceIn(1, 16)
        val sub = bands[0]
        val bass = bands[1]
        val lowMid = bands[2]
        val highMid = bands[3]
        val highs = bands[4]

        val fftLen = fft?.size ?: FFT_BINS
        val binHz = sampleRate.toFloat() / (fftLen * 2f)
        val minLog = ln(max(20f, cfg.freqMinHz)) / ln(2f)
        val maxLog = ln(max(cfg.freqMinHz + 200f, cfg.freqMaxHz)) / ln(2f)

        val gate = cfg.noiseGate.coerceIn(0f, 0.65f)
        val focus = cfg.peakFocus.coerceIn(0.3f, 4.5f)
        val arcSpan = cfg.arcSpan.coerceIn(0.15f, 1.0f)
        val arcCenterRad = (cfg.arcOffset * PI / 180.0).toFloat()

        for (i in 0 until RING_POINTS) {
            val fullAngle = (i.toFloat() / RING_POINTS) * TWO_PI
            val foldPos = ((i.toFloat() / RING_POINTS) * sym) % 1f
            val u = if (cfg.mirrorSymmetry) {
                if (foldPos < 0.5f) foldPos * 2f else (1f - foldPos) * 2f
            } else {
                foldPos
            }

            var mag = 0f
            if (isLive && fft != null && fft.size > 2) {
                val targetHz = 2f.pow(minLog + u * (maxLog - minLog))
                val binF = targetHz / binHz
                val binIdx = floor(binF).toInt().coerceIn(1, fft.size - 2)
                val frac = (binF - binIdx).coerceIn(0f, 1f)

                val lut0 = eqLut[binIdx.coerceAtMost(eqLut.lastIndex)]
                val lut1 = eqLut[(binIdx + 1).coerceAtMost(eqLut.lastIndex)]
                val v0 = fft[binIdx].coerceIn(0f, 1f) * lut0
                val v1 = fft[binIdx + 1].coerceIn(0f, 1f) * lut1
                val rawEQ = v0 * (1f - frac) + v1 * frac

                val gated = if (gate > 0f) max(0f, (rawEQ - gate) / max(0.15f, 1f - gate)) else rawEQ
                val baseFFT = max(0f, gated).pow(cfg.punchExponent * (0.65f + focus * 0.35f))

                when (cfg.spatialRouting) {
                    SpatialRouting.FOUR_CORNER -> {
                        val cornerAxis = abs(sin(2f * fullAngle)).pow(1.6f)
                        val verticalAxis = abs(sin(fullAngle)).pow(2.2f)
                        val sideAxis = abs(cos(fullAngle)).pow(2.2f)
                        val zoneBoost = cornerAxis * (bass * 0.72f + sub * 0.38f) +
                            verticalAxis * (highMid * 0.58f + lowMid * 0.32f) +
                            sideAxis * (highs * 0.52f + lowMid * 0.28f)
                        val gatedZone = max(0f, zoneBoost - gate * 0.65f)
                        mag = baseFFT * 0.68f + gatedZone.pow(max(0.7f, focus * 0.75f)) * 0.65f
                    }
                    SpatialRouting.VERTICAL -> {
                        val verticalAxis = abs(sin(fullAngle)).pow(1.8f)
                        val sideAxis = abs(cos(fullAngle)).pow(2.0f)
                        val cornerAxis = abs(sin(2f * fullAngle)).pow(2.2f)
                        val zoneBoost = verticalAxis * (sub * 0.62f + bass * 0.68f) +
                            sideAxis * (lowMid * 0.62f + highMid * 0.4f) +
                            cornerAxis * (highs * 0.58f)
                        val gatedZone = max(0f, zoneBoost - gate * 0.65f)
                        mag = baseFFT * 0.62f + gatedZone.pow(max(0.7f, focus * 0.75f)) * 0.72f
                    }
                    SpatialRouting.DIRECTIONAL -> {
                        val subPulse = abs(sin(fullAngle)).pow(2.4f) * (sub + flux[0] * 0.55f)
                        val snareSlap = abs(cos(fullAngle)).pow(2.4f) * (lowMid + flux[2] * 0.85f)
                        val hatDiag = abs(sin(2f * fullAngle)).pow(2.0f) * (highs * 0.75f + highMid * 0.42f)
                        val zoneBoost = subPulse * 0.62f + snareSlap * 0.68f + hatDiag * 0.52f + bass * 0.35f
                        val gatedZone = max(0f, zoneBoost - gate * 0.65f)
                        mag = baseFFT * 0.58f + gatedZone.pow(max(0.7f, focus * 0.75f)) * 0.75f
                    }
                    SpatialRouting.LOG_WRAP -> {
                        mag = baseFFT * 1.05f
                    }
                }

                if (gate < 0.12f) {
                    mag += sin(fullAngle * 24f + time * 16f) * highs * 0.035f
                }
            } else {
                val rawIdle = 0.08f +
                    0.06f * sin(u * TWO_PI + time * 2.1f) +
                    0.04f * cos(fullAngle * sym - time * 1.4f)
                mag = max(0f, rawIdle - gate * 0.35f)
            }

            if (arcSpan < 0.995f) {
                var diff = fullAngle - arcCenterRad
                diff = atan2(sin(diff), cos(diff))
                val halfArc = arcSpan * PI.toFloat()
                if (abs(diff) >= halfArc) {
                    mag = 0f
                } else {
                    val hann = 0.5f * (1f + cos(PI.toFloat() * diff / halfArc))
                    mag *= hann.pow(1.35f)
                }
            }

            targetSpectrum[i] = (mag * (cfg.waveAmplitude + modOffsets[ModTarget.AMPLITUDE.ordinal]).coerceIn(0.1f, 3.5f)).coerceIn(0f, 2.6f)
        }

        // Spatial smoothness passes
        val smoothPasses = cfg.spatialSmoothness.coerceIn(0, 5)
        var srcBuf = targetSpectrum
        var dstBuf = smoothScratch
        repeat(smoothPasses) {
            for (i in 0 until RING_POINTS) {
                val prev = srcBuf[(i - 1 + RING_POINTS) % RING_POINTS]
                val curr = srcBuf[i]
                val next = srcBuf[(i + 1) % RING_POINTS]
                dstBuf[i] = prev * 0.24f + curr * 0.52f + next * 0.24f
            }
            val tmp = srcBuf
            srcBuf = dstBuf
            dstBuf = tmp
        }

        // Temporal attack/decay for layer 0
        val layer0 = layerBuffers[0]
        for (i in 0 until RING_POINTS) {
            val targetVal = srcBuf[i]
            val rate = if (targetVal > layer0[i]) cfg.attackSpeed else cfg.decaySpeed
            layer0[i] += (targetVal - layer0[i]) * rate
        }

        // Staggered chromatic lag propagation for outer layers
        val count = cfg.layerCount.coerceIn(1, MAX_LAYERS)
        for (l in 1 until count) {
            val prevLayer = layerBuffers[l - 1]
            val currLayer = layerBuffers[l]
            val lag = max(0.06f, 1f - cfg.layerDecayLag * 0.82f)
            val attack = min(0.95f, lag * 1.25f)
            val decay = max(0.04f, lag * 0.36f)
            for (i in 0 until RING_POINTS) {
                val src = prevLayer[i]
                val r = if (src > currLayer[i]) attack else decay
                currLayer[i] += (src - currLayer[i]) * r
            }
        }
    }

    private fun DrawScope.renderBackground(
        cfg: VisualizerConfig,
        w: Float,
        h: Float,
        cx: Float,
        cy: Float,
        centerArtwork: ImageBitmap?,
        customBackdrop: ImageBitmap?,
    ) {
        val maxFlash = if (cfg.safetyLimiterEnabled) 0.22f else 0.45f
        val bassFlash = (bands[1] * cfg.bgBassFlash * 0.28f).coerceIn(0f, maxFlash)

        when (cfg.bgType) {
            BackdropType.VOID -> drawRect(Color.Black)
            BackdropType.TWILIGHT -> drawRect(brush = twilightBrush)
            BackdropType.NCS -> {
                if (cachedBgBrush == null || cachedBgW != w || cachedBgH != h || cachedBgType != BackdropType.NCS) {
                    cachedBgBrush = Brush.radialGradient(
                        colors = listOf(Color(0xFF0D1B3E), Color(0xFF040712), Color(0xFF010206)),
                        center = Offset(w * 0.5f, h * 0.5f),
                        radius = max(w, h) * 0.75f
                    )
                    cachedBgW = w
                    cachedBgH = h
                    cachedBgType = BackdropType.NCS
                }
                cachedBgBrush?.let { drawRect(brush = it) }
            }
            BackdropType.CYBER -> drawRect(brush = cyberBrush)
            BackdropType.CUSTOM -> drawRect(Color.Black)
        }

        val activeBackdrop = when {
            cfg.artworkAsBackdrop && centerArtwork != null -> centerArtwork
            cfg.bgType == BackdropType.CUSTOM && customBackdrop != null -> customBackdrop
            else -> null
        }

        if (activeBackdrop != null) {
            val imgW = activeBackdrop.width.toFloat().coerceAtLeast(1f)
            val imgH = activeBackdrop.height.toFloat().coerceAtLeast(1f)
            val bassPulse = 1f + bands[1] * cfg.bgBassZoom * 0.08f

            val baseW: Float
            val baseH: Float
            val offX: Float
            val offY: Float

            when (cfg.bgScaleMode) {
                BackdropScaleMode.FIT -> {
                    val s = min(w / imgW, h / imgH) * bassPulse
                    baseW = imgW * s
                    baseH = imgH * s
                    offX = 0f
                    offY = 0f
                }
                BackdropScaleMode.STRETCH -> {
                    baseW = w * bassPulse
                    baseH = h * bassPulse
                    offX = 0f
                    offY = 0f
                }
                BackdropScaleMode.ZOOM -> {
                    val s = max(w / imgW, h / imgH) * bassPulse
                    baseW = imgW * s
                    baseH = imgH * s
                    offX = 0f
                    offY = 0f
                }
                BackdropScaleMode.CUSTOM -> {
                    val coverScale = max(w / imgW, h / imgH)
                    baseW = imgW * coverScale * cfg.bgCustomScaleX * bassPulse
                    baseH = imgH * coverScale * cfg.bgCustomScaleY * bassPulse
                    offX = cfg.bgOffsetX * w * 0.5f
                    offY = cfg.bgOffsetY * h * 0.5f
                }
            }

            val dstX = ((w - baseW) * 0.5f + offX).roundToInt()
            val dstY = ((h - baseH) * 0.5f + offY).roundToInt()
            val dstW = baseW.roundToInt().coerceAtLeast(1)
            val dstH = baseH.roundToInt().coerceAtLeast(1)
            val blurAlpha = (0.78f - (cfg.bgBlur / 24f) * 0.30f).coerceIn(0.25f, 0.85f)

            val effectiveEffect = when {
                cfg.bgEffectMode != BackdropEffectMode.NONE -> cfg.bgEffectMode
                cfg.bgMirror -> BackdropEffectMode.MIRROR_H
                else -> BackdropEffectMode.NONE
            }

            when (effectiveEffect) {
                BackdropEffectMode.NONE -> {
                    drawImage(
                        image = activeBackdrop,
                        dstOffset = IntOffset(dstX, dstY),
                        dstSize = IntSize(dstW, dstH),
                        alpha = blurAlpha
                    )
                }
                BackdropEffectMode.MIRROR_H -> {
                    clipRect(left = 0f, top = 0f, right = w * 0.5f, bottom = h) {
                        drawImage(image = activeBackdrop, dstOffset = IntOffset(dstX, dstY), dstSize = IntSize(dstW, dstH), alpha = blurAlpha)
                    }
                    clipRect(left = w * 0.5f, top = 0f, right = w, bottom = h) {
                        scale(scaleX = -1f, scaleY = 1f, pivot = Offset(w * 0.5f, h * 0.5f)) {
                            drawImage(image = activeBackdrop, dstOffset = IntOffset(dstX, dstY), dstSize = IntSize(dstW, dstH), alpha = blurAlpha)
                        }
                    }
                }
                BackdropEffectMode.MIRROR_V -> {
                    clipRect(left = 0f, top = 0f, right = w, bottom = h * 0.5f) {
                        drawImage(image = activeBackdrop, dstOffset = IntOffset(dstX, dstY), dstSize = IntSize(dstW, dstH), alpha = blurAlpha)
                    }
                    clipRect(left = 0f, top = h * 0.5f, right = w, bottom = h) {
                        scale(scaleX = 1f, scaleY = -1f, pivot = Offset(w * 0.5f, h * 0.5f)) {
                            drawImage(image = activeBackdrop, dstOffset = IntOffset(dstX, dstY), dstSize = IntSize(dstW, dstH), alpha = blurAlpha)
                        }
                    }
                }
                BackdropEffectMode.QUAD_KALEIDO -> {
                    val hw = w * 0.5f
                    val hh = h * 0.5f
                    clipRect(0f, 0f, hw, hh) {
                        drawImage(image = activeBackdrop, dstOffset = IntOffset(dstX, dstY), dstSize = IntSize(dstW, dstH), alpha = blurAlpha)
                    }
                    clipRect(hw, 0f, w, hh) {
                        scale(-1f, 1f, pivot = Offset(hw, hh)) {
                            drawImage(image = activeBackdrop, dstOffset = IntOffset(dstX, dstY), dstSize = IntSize(dstW, dstH), alpha = blurAlpha)
                        }
                    }
                    clipRect(0f, hh, hw, h) {
                        scale(1f, -1f, pivot = Offset(hw, hh)) {
                            drawImage(image = activeBackdrop, dstOffset = IntOffset(dstX, dstY), dstSize = IntSize(dstW, dstH), alpha = blurAlpha)
                        }
                    }
                    clipRect(hw, hh, w, h) {
                        scale(-1f, -1f, pivot = Offset(hw, hh)) {
                            drawImage(image = activeBackdrop, dstOffset = IntOffset(dstX, dstY), dstSize = IntSize(dstW, dstH), alpha = blurAlpha)
                        }
                    }
                }
                BackdropEffectMode.FISH_HOOK -> {
                    // Base backdrop + concentric rotated fish-hook lens rings
                    drawImage(image = activeBackdrop, dstOffset = IntOffset(dstX, dstY), dstSize = IntSize(dstW, dstH), alpha = blurAlpha)
                    val hookTwist = (18f + bands[1] * 28f) * sin(time * 0.8f)
                    val minD = min(w, h)
                    for (ring in 1..3) {
                        val ringR = minD * (0.22f + ring * 0.14f)
                        shapePath.reset()
                        shapePath.addOval(androidx.compose.ui.geometry.Rect(cx - ringR, cy - ringR, cx + ringR, cy + ringR))
                        clipPath(shapePath) {
                            rotate(degrees = hookTwist * (if (ring % 2 == 0) 1f else -1f), pivot = Offset(cx, cy)) {
                                drawImage(
                                    image = activeBackdrop,
                                    dstOffset = IntOffset(dstX, dstY),
                                    dstSize = IntSize(dstW, dstH),
                                    alpha = blurAlpha * 0.55f
                                )
                            }
                        }
                    }
                }
            }
        } else if (cfg.bgType == BackdropType.NCS || cfg.bgType == BackdropType.TWILIGHT) {
            for (i in starsX.indices) {
                val twinkle = 0.35f + 0.65f * (0.5f + 0.5f * sin(time * 2.2f + starsPhase[i]))
                val sx = starsX[i] * w
                val sy = starsY[i] * h
                drawCircle(
                    color = Color.White.copy(alpha = twinkle * 0.55f),
                    radius = starsSize[i],
                    center = Offset(sx, sy)
                )
                if (cfg.bgMirror) {
                    drawCircle(
                        color = Color.White.copy(alpha = twinkle * 0.35f),
                        radius = starsSize[i],
                        center = Offset(w - sx, sy)
                    )
                }
            }
        }

        if (bassFlash > 0.01f) {
            val pulseColor = VisualizerMath.parseHexColor(cfg.palette.getOrElse(1) { "#00F0FF" }, bassFlash)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(pulseColor, Color.Transparent),
                    center = Offset(cx, cy),
                    radius = max(w, h) * 0.65f
                ),
                blendMode = BlendMode.Plus
            )
        }

        if (cfg.bgVignette > 0.02f) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = (cfg.bgVignette * 0.85f).coerceIn(0f, 0.92f))
                    ),
                    center = Offset(cx, cy),
                    radius = max(w, h) * 0.72f
                )
            )
        }
    }

    private fun respawnParticle(i: Int, randomStart: Boolean = false) {
        val p = particles[i]
        p.prevX = 0f
        p.prevY = 0f
        p.angle = Random.nextFloat() * TWO_PI
        p.z = if (randomStart) 0.1f + Random.nextFloat() * 0.9f else 1.0f
        val dist = if (randomStart) 0.08f + Random.nextFloat() * 0.5f else 0.18f + Random.nextFloat() * 0.14f
        p.x = cos(p.angle) * dist
        p.y = sin(p.angle) * dist
        p.vx = cos(p.angle) * (0.15f + Random.nextFloat() * 0.4f)
        p.vy = sin(p.angle) * (0.15f + Random.nextFloat() * 0.4f)
        p.vz = -(0.25f + Random.nextFloat() * 0.45f)
        p.size = Random.nextFloat()
        p.life = 0.6f + Random.nextFloat() * 0.8f
        p.age = if (randomStart) Random.nextFloat() * p.life else 0f
        p.spinSpeed = (Random.nextFloat() - 0.5f) * 3.5f
        p.colorIdx = Random.nextInt(8)
        p.hue = Random.nextFloat() * 360f
        p.active = true
    }

    private fun DrawScope.updateAndRenderParticles(
        cfg: VisualizerConfig,
        dt: Float,
        w: Float,
        h: Float,
        cx: Float,
        cy: Float,
        dynamicRadius: Float,
        maxParticleCap: Int = MAX_PARTICLES,
    ) {
        val activeCount = cfg.particleCount.coerceIn(0, minOf(MAX_PARTICLES, maxParticleCap))
        if (activeCount == 0) return

        val bass = bands[1]
        val surge = 1f + bass * max(0f, cfg.particleBassSurge + modOffsets[ModTarget.PARTICLE_SURGE.ordinal])
        val minDim = min(w, h)
        val dualA = VisualizerMath.parseHexColor(cfg.particleDualA)
        val dualB = VisualizerMath.parseHexColor(cfg.particleDualB)

        for (i in 0 until activeCount) {
            val p = particles[i]
            p.age += dt
            val maxLife = max(0.3f, cfg.particleLifespan * p.life)
            if (p.age >= maxLife) {
                respawnParticle(i, randomStart = false)
            }

            when (cfg.particleEmitter) {
                ParticleEmitter.ZWARP -> {
                    p.z += p.vz * cfg.particleBaseSpeed * surge * dt * 0.45f
                    if (p.z <= 0.05f) {
                        respawnParticle(i, randomStart = false)
                    }
                }
                ParticleEmitter.RADIAL, ParticleEmitter.PEAKS -> {
                    p.x += p.vx * cfg.particleBaseSpeed * surge * dt * 0.35f
                    p.y += p.vy * cfg.particleBaseSpeed * surge * dt * 0.35f
                }
                ParticleEmitter.VORTEX -> {
                    val rotDelta = (0.8f + bass * 1.4f) * cfg.particleBaseSpeed * dt
                    val cosR = cos(rotDelta)
                    val sinR = sin(rotDelta)
                    val nx = p.x * cosR - p.y * sinR
                    val ny = p.x * sinR + p.y * cosR
                    p.x = nx * (1f + dt * 0.25f * surge)
                    p.y = ny * (1f + dt * 0.25f * surge)
                }
                ParticleEmitter.EMBERS -> {
                    p.x += (p.vx * 0.2f + sin(time * 2f + i) * cfg.particleTurbulence * 0.15f) * dt
                    p.y -= (0.28f + bass * 0.35f) * cfg.particleBaseSpeed * dt
                }
            }

            p.vx = p.vx * cfg.particleDrag + cfg.particleGravityX * dt * 0.2f
            p.vy = p.vy * cfg.particleDrag + cfg.particleGravityY * dt * 0.2f
            p.angle += p.spinSpeed * cfg.particleSpin * dt

            val lifeRatio = (p.age / maxLife).coerceIn(0f, 1f)
            val fade = sin(lifeRatio * PI.toFloat()).coerceIn(0f, 1f)

            val screenX: Float
            val screenY: Float
            val perspectiveScale: Float
            if (cfg.particleEmitter == ParticleEmitter.ZWARP) {
                val invZ = 1f / max(0.08f, p.z)
                screenX = cx + p.x * minDim * 0.42f * invZ
                screenY = cy + p.y * minDim * 0.42f * invZ
                perspectiveScale = invZ.coerceIn(0.4f, 2.8f)
            } else if (cfg.particleEmitter == ParticleEmitter.EMBERS) {
                screenX = cx + p.x * w * 0.5f
                screenY = cy + p.y * h * 0.5f
                perspectiveScale = 1f
            } else {
                screenX = cx + p.x * (dynamicRadius + minDim * 0.32f)
                screenY = cy + p.y * (dynamicRadius + minDim * 0.32f)
                perspectiveScale = 1f
            }

            if (screenX < -60f || screenX > w + 60f || screenY < -60f || screenY > h + 60f) {
                respawnParticle(i, randomStart = false)
                continue
            }

            val baseSize = cfg.particleSizeMin + p.size * (cfg.particleSizeMax - cfg.particleSizeMin)
            val pulseMult = if (cfg.particleBassSizePulse) (1f + bass * 0.45f) else 1f
            val r = max(1f, baseSize * 0.5f * perspectiveScale * pulseMult)

            val flashBoost = if (cfg.particleBeatFlash) (1f + flux[1] * 0.5f) else 1f
            val alpha = (cfg.particleOpacity * fade * flashBoost).coerceIn(0f, 1f)

            val color = when (cfg.particleColorMode) {
                ParticleColorMode.WHITE -> Color.White.copy(alpha = alpha)
                ParticleColorMode.THEME -> VisualizerMath.parseHexColor(
                    cfg.palette[p.colorIdx % cfg.palette.size],
                    alpha
                )
                ParticleColorMode.CHROMATIC -> Color.hsl((p.hue + time * 40f) % 360f, 0.9f, 0.65f, alpha)
                ParticleColorMode.DUAL -> if (p.colorIdx % 2 == 0) dualA.copy(alpha = alpha) else dualB.copy(alpha = alpha)
            }

            if (!cfg.reduceMotion && cfg.particleTrail > 0.02f && p.prevX != 0f && p.prevY != 0f) {
                val trailDx = (screenX - p.prevX) * (1f + cfg.particleTrail * 4.5f)
                val trailDy = (screenY - p.prevY) * (1f + cfg.particleTrail * 4.5f)
                drawLine(
                    color = color.copy(alpha = (alpha * 0.45f * cfg.particleTrail).coerceIn(0f, 0.8f)),
                    start = Offset(screenX - trailDx, screenY - trailDy),
                    end = Offset(screenX, screenY),
                    strokeWidth = max(1f, r * 0.75f),
                    cap = StrokeCap.Round,
                    blendMode = BlendMode.Plus
                )
            }
            p.prevX = screenX
            p.prevY = screenY

            drawParticleShape(cfg.particleShape, screenX, screenY, r, p.angle, color)
        }
    }

    private fun DrawScope.drawParticleShape(
        shape: ParticleShape,
        x: Float,
        y: Float,
        r: Float,
        angle: Float,
        color: Color,
    ) {
        when (shape) {
            ParticleShape.BOKEH -> {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = color.alpha), color, Color.Transparent),
                        center = Offset(x, y),
                        radius = r * 1.4f
                    ),
                    radius = r * 1.4f,
                    center = Offset(x, y),
                    blendMode = BlendMode.Plus
                )
            }
            ParticleShape.RING -> {
                drawCircle(
                    color = color,
                    radius = r,
                    center = Offset(x, y),
                    style = Stroke(width = max(1f, r * 0.25f)),
                    blendMode = BlendMode.Plus
                )
            }
            ParticleShape.STREAK -> {
                rotate(degrees = (angle * 180f / PI.toFloat()), pivot = Offset(x, y)) {
                    drawLine(
                        color = color,
                        start = Offset(x - r * 1.8f, y),
                        end = Offset(x + r * 1.8f, y),
                        strokeWidth = max(1.2f, r * 0.42f),
                        cap = StrokeCap.Round,
                        blendMode = BlendMode.Plus
                    )
                }
            }
            ParticleShape.DIAMOND -> {
                shapePath.reset()
                shapePath.moveTo(x, y - r)
                shapePath.lineTo(x + r * 0.72f, y)
                shapePath.lineTo(x, y + r)
                shapePath.lineTo(x - r * 0.72f, y)
                shapePath.close()
                drawPath(shapePath, color = color, blendMode = BlendMode.Plus)
            }
            ParticleShape.HEXAGON -> {
                shapePath.reset()
                for (k in 0 until 6) {
                    val a = k * (PI / 3.0).toFloat() + angle
                    val px = x + cos(a) * r
                    val py = y + sin(a) * r
                    if (k == 0) shapePath.moveTo(px, py) else shapePath.lineTo(px, py)
                }
                shapePath.close()
                drawPath(shapePath, color = color, style = Stroke(width = max(1f, r * 0.28f)), blendMode = BlendMode.Plus)
            }
            ParticleShape.STAR -> {
                shapePath.reset()
                for (k in 0 until 8) {
                    val rad = if (k % 2 == 0) r * 1.3f else r * 0.35f
                    val a = k * (PI / 4.0).toFloat() + angle
                    val px = x + cos(a) * rad
                    val py = y + sin(a) * rad
                    if (k == 0) shapePath.moveTo(px, py) else shapePath.lineTo(px, py)
                }
                shapePath.close()
                drawPath(shapePath, color = color, blendMode = BlendMode.Plus)
            }
        }
    }

    private fun spawnShockwave() {
        for (sw in shockwaves) {
            if (!sw.active) {
                sw.active = true
                sw.radius = 1f
                sw.alpha = 0.85f
                sw.colorIdx = Random.nextInt(8)
                return
            }
        }
    }

    private fun DrawScope.updateAndRenderShockwaves(
        cfg: VisualizerConfig,
        dt: Float,
        cx: Float,
        cy: Float,
        baseRadius: Float,
    ) {
        if (!cfg.shockwaves) return
        for (sw in shockwaves) {
            if (!sw.active) continue
            sw.radius += dt * (2.6f + bands[1] * 1.8f)
            sw.alpha -= dt * 1.15f
            if (sw.alpha <= 0.02f) {
                sw.active = false
                continue
            }
            val color = VisualizerMath.parseHexColor(cfg.palette[sw.colorIdx % cfg.palette.size], sw.alpha * 0.65f)
            drawCircle(
                color = color,
                radius = baseRadius * sw.radius,
                center = Offset(cx, cy),
                style = Stroke(width = max(1.5f, 4f * sw.alpha)),
                blendMode = BlendMode.Plus
            )
        }
    }

    private fun traceCatmullRomClosed(
        path: Path,
        xs: FloatArray,
        ys: FloatArray,
        tension: Float,
        reverse: Boolean,
    ) {
        val n = RING_POINTS
        val t = tension.coerceIn(0f, 0.85f)
        val firstIdx = if (reverse) n - 1 else 0
        if (reverse) {
            path.moveTo(xs[firstIdx], ys[firstIdx])
        } else {
            path.moveTo(xs[firstIdx], ys[firstIdx])
        }

        if (t < 0.02f) {
            for (step in 1 until n) {
                val idx = if (reverse) n - 1 - step else step
                path.lineTo(xs[idx], ys[idx])
            }
            path.close()
            return
        }

        val scale = t * 0.5f
        for (step in 0 until n) {
            val i0 = if (reverse) (n - 1 - ((step - 1 + n) % n)) else ((step - 1 + n) % n)
            val i1 = if (reverse) (n - 1 - (step % n)) else (step % n)
            val i2 = if (reverse) (n - 1 - ((step + 1) % n)) else ((step + 1) % n)
            val i3 = if (reverse) (n - 1 - ((step + 2) % n)) else ((step + 2) % n)

            val cp1x = xs[i1] + (xs[i2] - xs[i0]) * scale
            val cp1y = ys[i1] + (ys[i2] - ys[i0]) * scale
            val cp2x = xs[i2] - (xs[i3] - xs[i1]) * scale
            val cp2y = ys[i2] - (ys[i3] - ys[i1]) * scale

            path.cubicTo(cp1x, cp1y, cp2x, cp2y, xs[i2], ys[i2])
        }
        path.close()
    }

    private fun DrawScope.renderSpectrum(
        cfg: VisualizerConfig,
        cx: Float,
        cy: Float,
        baseRadius: Float,
        dynamicRadius: Float,
    ) {
        val count = cfg.layerCount.coerceIn(1, MAX_LAYERS)
        val maxWavePx = baseRadius * 0.72f
        val angleBase = -HALF_PI + rotation

        if (cfg.glowIntensity > 0.05f) {
            val haloR = dynamicRadius * 1.85f
            val c1 = VisualizerMath.parseHexColor(
                cfg.palette.getOrElse(1) { "#00F0FF" },
                0.22f * cfg.glowIntensity * (0.6f + bands[1] * 0.6f)
            )
            val c2 = VisualizerMath.parseHexColor(
                cfg.palette.getOrElse(min(3, count - 1)) { "#FF267E" },
                0.13f * cfg.glowIntensity
            )
            drawCircle(
                brush = Brush.radialGradient(
                    0f to Color.Transparent,
                    0.52f to c1,
                    0.75f to c2,
                    1f to Color.Transparent,
                    center = Offset(cx, cy),
                    radius = haloR
                ),
                radius = haloR,
                center = Offset(cx, cy),
                blendMode = BlendMode.Plus
            )
        }

        for (l in count - 1 downTo 0) {
            val buf = layerBuffers[l]
            val hex = cfg.palette[l % cfg.palette.size]
            val spreadScale = 1f + l * cfg.layerSpread * 0.18f
            val layerBaseR = dynamicRadius + l * cfg.layerSpread * 6.5f

            for (i in 0 until RING_POINTS) {
                val theta = (i.toFloat() / RING_POINTS) * TWO_PI + angleBase
                val cosT = cos(theta)
                val sinT = sin(theta)
                val mag = buf[i] * spreadScale

                var rOut = layerBaseR + mag * maxWavePx
                var rIn = dynamicRadius * 0.94f

                when (cfg.renderMode) {
                    RenderMode.RIBBON -> {
                        val thick = max(4f, baseRadius * 0.03f)
                        rOut = layerBaseR + mag * maxWavePx * 0.34f
                        rIn = max(dynamicRadius * 0.36f, layerBaseR - thick - mag * maxWavePx * 0.52f)
                    }
                    RenderMode.BIDIRECTIONAL -> {
                        rOut = layerBaseR + mag * maxWavePx * 0.72f
                        rIn = max(dynamicRadius * 0.28f, dynamicRadius - mag * maxWavePx * 0.45f)
                    }
                    RenderMode.DUALLINE -> {
                        rOut = layerBaseR + mag * maxWavePx * 0.82f
                        rIn = max(dynamicRadius * 0.35f, dynamicRadius - max(5f, baseRadius * 0.04f) - mag * maxWavePx * 0.28f)
                    }
                    else -> Unit
                }

                outerX[i] = cx + cosT * rOut
                outerY[i] = cy + sinT * rOut
                innerX[i] = cx + cosT * rIn
                innerY[i] = cy + sinT * rIn
            }

            when (cfg.renderMode) {
                RenderMode.SINGLELINE -> {
                    primaryPath.reset()
                    traceCatmullRomClosed(primaryPath, outerX, outerY, cfg.curveTension, reverse = false)
                    val alpha = if (l == 0) 1f else max(0.18f, 0.65f - l * 0.12f)
                    val strokeW = if (l == 0) max(1.2f, cfg.strokeWidth) else max(0.75f, cfg.strokeWidth * max(0.35f, 0.72f - l * 0.1f))
                    val color = VisualizerMath.parseHexColor(hex, alpha)
                    if (cfg.glowIntensity > 0.05f && (l == 0 || l == count - 1)) {
                        drawPath(primaryPath, color = color.copy(alpha = alpha * 0.35f), style = Stroke(width = strokeW * 2.8f), blendMode = BlendMode.Plus)
                    }
                    drawPath(primaryPath, color = color, style = Stroke(width = strokeW))
                    if (l == 0) {
                        drawPath(primaryPath, color = Color.White.copy(alpha = 0.85f), style = Stroke(width = max(0.7f, cfg.strokeWidth * 0.42f)))
                    }
                }

                RenderMode.DUALLINE -> {
                    val alpha = if (l == 0) 0.98f else max(0.2f, 0.62f - l * 0.12f)
                    val strokeW = if (l == 0) max(1.1f, cfg.strokeWidth) else max(0.7f, cfg.strokeWidth * 0.6f)
                    val color = VisualizerMath.parseHexColor(hex, alpha)

                    primaryPath.reset()
                    traceCatmullRomClosed(primaryPath, outerX, outerY, cfg.curveTension, reverse = false)
                    drawPath(primaryPath, color = color, style = Stroke(width = strokeW))

                    secondaryPath.reset()
                    traceCatmullRomClosed(secondaryPath, innerX, innerY, cfg.curveTension, reverse = false)
                    drawPath(secondaryPath, color = color.copy(alpha = alpha * 0.82f), style = Stroke(width = strokeW))
                }

                RenderMode.BARS -> {
                    val alpha = if (l == 0) 0.98f else max(0.28f, 0.82f - l * 0.1f)
                    val color = VisualizerMath.parseHexColor(hex, alpha)
                    val strokeW = max(1.5f, cfg.strokeWidth * (1f + l * 0.18f))
                    for (i in 0 until RING_POINTS step 2) {
                        drawLine(
                            color = color,
                            start = Offset(innerX[i], innerY[i]),
                            end = Offset(outerX[i], outerY[i]),
                            strokeWidth = strokeW,
                            cap = StrokeCap.Round
                        )
                    }
                }

                RenderMode.RIBBON, RenderMode.BIDIRECTIONAL -> {
                    primaryPath.reset()
                    primaryPath.fillType = PathFillType.EvenOdd
                    traceCatmullRomClosed(primaryPath, outerX, outerY, cfg.curveTension, reverse = false)
                    secondaryPath.reset()
                    traceCatmullRomClosed(secondaryPath, innerX, innerY, cfg.curveTension, reverse = true)
                    primaryPath.addPath(secondaryPath)

                    val alpha = if (l == 0) 0.95f else max(0.32f, 0.85f - l * 0.1f)
                    drawPath(primaryPath, color = VisualizerMath.parseHexColor(hex, alpha))

                    if (l == 0) {
                        secondaryPath.reset()
                        traceCatmullRomClosed(secondaryPath, outerX, outerY, cfg.curveTension, reverse = false)
                        drawPath(secondaryPath, color = Color.White.copy(alpha = 0.85f), style = Stroke(width = cfg.strokeWidth * 0.85f))
                    }
                }

                RenderMode.STACKED, RenderMode.HYBRID -> {
                    primaryPath.reset()
                    primaryPath.fillType = PathFillType.NonZero
                    traceCatmullRomClosed(primaryPath, outerX, outerY, cfg.curveTension, reverse = false)
                    val alpha = if (l == 0) 0.98f else max(0.55f, 0.96f - l * 0.06f)
                    drawPath(primaryPath, color = VisualizerMath.parseHexColor(hex, alpha))
                    if (l == 0 && cfg.strokeWidth > 0.4f) {
                        drawPath(primaryPath, color = Color.White, style = Stroke(width = cfg.strokeWidth * 0.7f))
                    }
                }
            }

            if (cfg.renderMode == RenderMode.HYBRID && l == 0) {
                val strokeW = max(1.4f, cfg.strokeWidth * 0.85f)
                for (i in 0 until RING_POINTS step 2) {
                    val theta = (i.toFloat() / RING_POINTS) * TWO_PI + angleBase
                    val rStart = dynamicRadius * 1.01f
                    val rEnd = dynamicRadius + buf[i] * maxWavePx * 1.18f + 6f
                    drawLine(
                        color = Color.White.copy(alpha = 0.88f),
                        start = Offset(cx + cos(theta) * rStart, cy + sin(theta) * rStart),
                        end = Offset(cx + cos(theta) * rEnd, cy + sin(theta) * rEnd),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                        blendMode = BlendMode.Plus
                    )
                }
            }
        }

        // Fast Chromatic RGB Aberration Glitch Split (DPI-scaled for mobile screens)
        val effectiveChroma = (cfg.chromaticPulse + modOffsets[ModTarget.CHROMA.ordinal]).coerceAtLeast(0f)
        if (aberration > 0.08f && effectiveChroma > 0.05f) {
            val shift = aberration * effectiveChroma * (baseRadius * 0.032f).coerceAtLeast(2.5f)
            val alpha = (0.32f + aberration * effectiveChroma * 0.35f).coerceIn(0.15f, 0.88f)
            val strokeW = max(2.0f, cfg.strokeWidth * 1.15f)

            if (cfg.renderMode == RenderMode.BARS) {
                translate(-shift, -shift * 0.35f) {
                    for (i in 0 until RING_POINTS step 2) {
                        drawLine(Color(0xFF00F0FF).copy(alpha = alpha), Offset(innerX[i], innerY[i]), Offset(outerX[i], outerY[i]), strokeWidth = strokeW, cap = StrokeCap.Round, blendMode = BlendMode.Plus)
                    }
                }
                translate(shift, shift * 0.35f) {
                    for (i in 0 until RING_POINTS step 2) {
                        drawLine(Color(0xFFFF1E56).copy(alpha = alpha), Offset(innerX[i], innerY[i]), Offset(outerX[i], outerY[i]), strokeWidth = strokeW, cap = StrokeCap.Round, blendMode = BlendMode.Plus)
                    }
                }
            } else {
                primaryPath.reset()
                traceCatmullRomClosed(primaryPath, outerX, outerY, cfg.curveTension, reverse = false)

                translate(-shift, -shift * 0.35f) {
                    drawPath(primaryPath, color = Color(0xFF00F0FF).copy(alpha = alpha), style = Stroke(width = strokeW), blendMode = BlendMode.Plus)
                }
                translate(shift, shift * 0.35f) {
                    drawPath(primaryPath, color = Color(0xFFFF1E56).copy(alpha = alpha), style = Stroke(width = strokeW), blendMode = BlendMode.Plus)
                }
            }
        }
    }

    private fun DrawScope.renderCenterEmblem(
        cfg: VisualizerConfig,
        cx: Float,
        cy: Float,
        dynamicRadius: Float,
        artwork: ImageBitmap?,
    ) {
        if (cfg.emblemStyle == EmblemStyle.NONE) return
        val r = dynamicRadius * 0.90f

        drawCircle(
            color = Color(0xFF05070E),
            radius = r,
            center = Offset(cx, cy)
        )

        if (artwork != null) {
            if (cfg.emblemCircularCrop) {
                emblemClipPath.reset()
                emblemClipPath.addOval(
                    androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r)
                )
                clipPath(emblemClipPath) {
                    drawImage(
                        image = artwork,
                        dstOffset = IntOffset((cx - r).roundToInt(), (cy - r).roundToInt()),
                        dstSize = IntSize((r * 2f).roundToInt(), (r * 2f).roundToInt())
                    )
                }
            } else {
                val side = r * 1.35f
                drawImage(
                    image = artwork,
                    dstOffset = IntOffset((cx - side * 0.5f).roundToInt(), (cy - side * 0.5f).roundToInt()),
                    dstSize = IntSize(side.roundToInt(), side.roundToInt())
                )
            }
        } else {
            when (cfg.emblemStyle) {
                EmblemStyle.PRISM -> {
                    val triR = r * 0.46f
                    shapePath.reset()
                    for (k in 0 until 3) {
                        val a = k * (TWO_PI / 3f) - HALF_PI + rotation * 0.4f
                        val px = cx + cos(a) * triR
                        val py = cy + sin(a) * triR
                        if (k == 0) shapePath.moveTo(px, py) else shapePath.lineTo(px, py)
                    }
                    shapePath.close()
                    drawPath(
                        shapePath,
                        color = VisualizerMath.parseHexColor(cfg.palette.getOrElse(1) { "#00F0FF" }, 0.9f),
                        style = Stroke(width = 2.5f)
                    )
                }
                EmblemStyle.PULSE -> {
                    val pulseR = r * (0.28f + bands[1] * 0.25f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White,
                                VisualizerMath.parseHexColor(cfg.palette.getOrElse(1) { "#00F0FF" }, 0.85f),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy),
                            radius = pulseR
                        ),
                        radius = pulseR,
                        center = Offset(cx, cy)
                    )
                }
                EmblemStyle.WAVE -> {
                    val bars = 12
                    val barW = r * 0.08f
                    val startX = cx - (bars * barW * 1.4f) * 0.5f
                    for (b in 0 until bars) {
                        val hFrac = (0.2f + layerBuffers[0][(b * 12) % RING_POINTS] * 0.8f).coerceIn(0.15f, 1.1f)
                        val bh = r * 0.55f * hFrac
                        val bx = startX + b * barW * 1.4f
                        drawLine(
                            color = VisualizerMath.parseHexColor(cfg.palette[b % cfg.palette.size]),
                            start = Offset(bx, cy - bh * 0.5f),
                            end = Offset(bx, cy + bh * 0.5f),
                            strokeWidth = barW,
                            cap = StrokeCap.Round
                        )
                    }
                }
                EmblemStyle.MINIMAL, EmblemStyle.NONE -> Unit
            }
        }

        if (cfg.emblemGlowBorder) {
            drawCircle(
                color = VisualizerMath.parseHexColor(cfg.palette.getOrElse(1) { "#00F0FF" }, 0.65f),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 2.2f),
                blendMode = BlendMode.Plus
            )
        }
    }
}
