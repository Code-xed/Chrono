package com.chrono.visualizer.model

import kotlinx.serialization.Serializable

@Serializable
enum class RenderMode(val id: String, val label: String) {
    STACKED("stacked", "Stacked"),
    RIBBON("ribbon", "Ribbon"),
    SINGLELINE("singleline", "Single Line"),
    DUALLINE("dualline", "Dual Line"),
    BARS("bars", "Bars"),
    HYBRID("hybrid", "Hybrid"),
    BIDIRECTIONAL("bidirectional", "Bidirectional");

    companion object {
        fun fromId(id: String): RenderMode = entries.find { it.id == id } ?: STACKED
    }
}

@Serializable
enum class EmblemStyle(val id: String, val label: String) {
    MINIMAL("minimal", "Minimal"),
    PULSE("pulse", "Pulse"),
    WAVE("wave", "Wave"),
    PRISM("prism", "Prism"),
    NONE("none", "None");

    companion object {
        fun fromId(id: String): EmblemStyle = entries.find { it.id == id } ?: PRISM
    }
}

@Serializable
enum class SpatialRouting(val id: String, val label: String) {
    FOUR_CORNER("4corner", "4-Corner"),
    VERTICAL("vertical", "Vertical"),
    LOG_WRAP("logwrap", "Log Wrap"),
    DIRECTIONAL("directional", "Directional");

    companion object {
        fun fromId(id: String): SpatialRouting = entries.find { it.id == id } ?: FOUR_CORNER
    }
}

@Serializable
enum class ParticleEmitter(val id: String, val label: String) {
    ZWARP("zwarp", "Z-Warp"),
    RADIAL("radial", "Radial"),
    PEAKS("peaks", "Peaks"),
    VORTEX("vortex", "Vortex"),
    EMBERS("embers", "Embers");

    companion object {
        fun fromId(id: String): ParticleEmitter = entries.find { it.id == id } ?: ZWARP
    }
}

@Serializable
enum class ParticleShape(val id: String, val label: String) {
    BOKEH("bokeh", "Bokeh"),
    STAR("star", "Star"),
    DIAMOND("diamond", "Diamond"),
    HEXAGON("hexagon", "Hexagon"),
    STREAK("streak", "Streak"),
    RING("ring", "Ring");

    companion object {
        fun fromId(id: String): ParticleShape = entries.find { it.id == id } ?: BOKEH
    }
}

@Serializable
enum class ParticleColorMode(val id: String, val label: String) {
    WHITE("white", "White"),
    THEME("theme", "Theme"),
    CHROMATIC("chromatic", "Chromatic"),
    DUAL("dual", "Dual");

    companion object {
        fun fromId(id: String): ParticleColorMode = entries.find { it.id == id } ?: WHITE
    }
}

@Serializable
enum class BackdropType(val id: String, val label: String) {
    TWILIGHT("twilight", "Twilight Ocean"),
    NCS("ncs", "NCS Starry Sky"),
    CYBER("cyber", "Cyber Horizon"),
    VOID("void", "Pure OLED Void"),
    CUSTOM("custom", "Custom Image"),
    VIDEO("video", "Loop Video");

    companion object {
        fun fromId(id: String): BackdropType = entries.find { it.id == id } ?: TWILIGHT
    }
}

@Serializable
enum class BackdropScaleMode(val id: String, val label: String) {
    FIT("fit", "Fit"),
    STRETCH("stretch", "Stretch"),
    ZOOM("zoom", "Zoom / Crop"),
    CUSTOM("custom", "Custom Free");

    companion object {
        fun fromId(id: String): BackdropScaleMode = entries.find { it.id == id } ?: ZOOM
    }
}

@Serializable
enum class BackdropEffectMode(val id: String, val label: String) {
    NONE("none", "None"),
    MIRROR_H("mirror_h", "Mirror H"),
    MIRROR_V("mirror_v", "Mirror V"),
    QUAD_KALEIDO("quad", "Quad Kaleido"),
    FISH_HOOK("fish_hook", "Fish-Hook");

    companion object {
        fun fromId(id: String): BackdropEffectMode = entries.find { it.id == id } ?: NONE
    }
}

@Serializable
enum class RenderScale(val id: String, val label: String) {
    AUTO("auto", "Auto"),
    ONE_X("1x", "1x Fast"),
    ONE_FIVE_X("1.5x", "1.5x"),
    TWO_X("2x", "2x Crisp");

    companion object {
        fun fromId(id: String): RenderScale = entries.find { it.id == id } ?: AUTO
    }
}

@Serializable
enum class VideoOrientation(val id: String, val label: String) {
    LANDSCAPE("landscape", "Landscape"),
    PORTRAIT("portrait", "Portrait"),
    CUSTOM("custom", "Custom");

    companion object {
        fun fromId(id: String): VideoOrientation = entries.find { it.id == id } ?: LANDSCAPE
    }
}

@Serializable
data class VideoRecordingConfig(
    val isRecording: Boolean = false,
    val orientation: VideoOrientation = VideoOrientation.LANDSCAPE,
    val resolutionWidth: Int = 1920,
    val resolutionHeight: Int = 1080,
    val frameRate: Int = 30,
    val maxDurationMs: Long = 60000,
    val outputPath: String = "/sdcard/ChronoVisualizerVideo.mp4"
) {
    companion object {
        val DEFAULT = VideoRecordingConfig()
    }
}

@Serializable
enum class ModSource(val label: String) {
    SUB("Sub"),
    BASS("Bass"),
    LOW_MID("Snare"),
    HIGH_MID("Vocal"),
    HIGHS("Air"),
    ONSET("Onset"),
    BEAT_PHASE("Beat Phase"),
    LOUDNESS("Loudness"),
    CENTROID("Centroid"),
    LFO_SINE("LFO Sine"),
    LFO_TRI("LFO Tri"),
}

@Serializable
enum class ModCurve(val label: String) {
    LINEAR("Linear"),
    EXP("Exp"),
    LOG("Log"),
    S_CURVE("S-Curve"),
}

@Serializable
enum class ModTarget(val label: String) {
    AMPLITUDE("Wave Amp"),
    RADIUS("Base Radius"),
    ROTATION("Rotation"),
    GLOW("Glow"),
    ZOOM("Bass Zoom"),
    CHROMA("Chroma"),
    PARTICLE_SURGE("Particle Surge"),
    BLUR("Backdrop Blur"),
}

@Serializable
data class ModulationRoute(
    val id: String,
    val source: ModSource = ModSource.BASS,
    val target: ModTarget = ModTarget.AMPLITUDE,
    val curve: ModCurve = ModCurve.LINEAR,
    val amount: Float = 0.35f,
    val offset: Float = 0f,
    val invert: Boolean = false,
    val enabled: Boolean = true,
)

@Serializable
data class ParametricEqBand(
    val id: String,
    val label: String,
    val freq: Float,
    val gain: Float,
    val q: Float,
    val color: String,
    val enabled: Boolean = true,
)

@Serializable
data class VisualizerConfig(
    val schemaVersion: Int = 2,
    val id: String = "remix-nation-prism",
    val name: String = "Remix Nation Prism",
    val tag: String = "Chromatic Stack",
    // Geometry & Multi-Layer Spectrum
    val renderMode: RenderMode = RenderMode.STACKED,
    val symmetry: Int = 2,
    val mirrorSymmetry: Boolean = true,
    val baseRadiusPct: Float = 0.23f,
    val waveAmplitude: Float = 1.35f,
    val noiseGate: Float = 0.04f,
    val peakFocus: Float = 1.25f,
    val spatialSmoothness: Int = 1,
    val arcSpan: Float = 1.0f,
    val arcOffset: Float = 0f,
    val freqMinHz: Float = 28f,
    val freqMaxHz: Float = 11000f,
    val curveTension: Float = 0.25f,
    val strokeWidth: Float = 2.2f,
    val layerCount: Int = 6,
    val layerSpread: Float = 0.38f,
    val layerDecayLag: Float = 0.55f,
    val glowIntensity: Float = 0.85f,
    val autoRotate: Float = 0.12f,
    val bassRotateBoost: Float = 0.45f,
    val palette: List<String> = DEFAULT_PALETTE,
    // Center Emblem
    val emblemStyle: EmblemStyle = EmblemStyle.PRISM,
    val emblemCircularCrop: Boolean = true,
    val emblemGlowBorder: Boolean = true,
    val showMusicArtwork: Boolean = true,
    // 5-Band Parametric EQ & Spatial Impact
    val spatialRouting: SpatialRouting = SpatialRouting.FOUR_CORNER,
    val parametricEQ: List<ParametricEqBand> = DEFAULT_PARAMETRIC_EQ,
    val punchExponent: Float = 1.55f,
    val attackSpeed: Float = 0.82f,
    val decaySpeed: Float = 0.22f,
    val shakeIntensity: Float = 0.72f,
    val bassZoom: Float = 0.65f,
    val chromaticPulse: Float = 0.75f,
    val shockwaves: Boolean = true,
    // Atomic Particle Studio
    val particleCount: Int = 460,
    val particleEmitter: ParticleEmitter = ParticleEmitter.ZWARP,
    val particleShape: ParticleShape = ParticleShape.BOKEH,
    val particleSizeMin: Float = 2.5f,
    val particleSizeMax: Float = 12.5f,
    val particleOpacity: Float = 0.85f,
    val particleTrail: Float = 0.22f,
    val particleBaseSpeed: Float = 1.15f,
    val particleBassSurge: Float = 2.4f,
    val particleGravityX: Float = 0f,
    val particleGravityY: Float = 0f,
    val particleTurbulence: Float = 0.35f,
    val particleDrag: Float = 0.985f,
    val particleSpin: Float = 0.4f,
    val particleLifespan: Float = 2.4f,
    val particleColorMode: ParticleColorMode = ParticleColorMode.WHITE,
    val particleDualA: String = "#00F0FF",
    val particleDualB: String = "#FF2A85",
    val particleBassSizePulse: Boolean = true,
    val particleBeatFlash: Boolean = true,
    // Cinematic Background & Performance FX
    val bgType: BackdropType = BackdropType.TWILIGHT,
    val bgMirror: Boolean = false,
    val bgBlur: Float = 2f,
    val bgVignette: Float = 0.55f,
    val bgBassZoom: Float = 0.65f,
    val bgBassFlash: Float = 0.35f,
    val bgScaleMode: BackdropScaleMode = BackdropScaleMode.ZOOM,
    val bgEffectMode: BackdropEffectMode = BackdropEffectMode.NONE,
    val bgOffsetX: Float = 0f,
    val bgOffsetY: Float = 0f,
    val bgCustomScaleX: Float = 1f,
    val bgCustomScaleY: Float = 1f,
    val artworkAsBackdrop: Boolean = false,
    val videoBackdropUri: String? = null,
    val autoFetchAnimatedArtwork: Boolean = false,
    val renderScale: RenderScale = RenderScale.AUTO,
    val videoRecording: VideoRecordingConfig = VideoRecordingConfig.DEFAULT,
    // v2: Modulation Matrix, Safety & Adaptive Theming
    val modulationRoutes: List<ModulationRoute> = emptyList(),
    val safetyLimiterEnabled: Boolean = true,
    val reduceMotion: Boolean = false,
    val adaptiveArtworkPalette: Boolean = false,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
        const val MAX_PARTICLES = 1500
        const val RING_POINTS = 180
        const val MAX_LAYERS = 8

        val DEFAULT_PALETTE = listOf(
            "#FFFFFF", "#00F0FF", "#2D6BFF", "#D926FF",
            "#FF2667", "#FF9900", "#FFE600", "#00FF99"
        )

        val DEFAULT_PARAMETRIC_EQ = listOf(
            ParametricEqBand("sub", "Sub", 42f, 1.35f, 1.4f, "#FF2667", true),
            ParametricEqBand("bass", "Bass", 110f, 1.45f, 1.6f, "#FF9900", true),
            ParametricEqBand("lowMid", "Snare", 320f, 1.15f, 1.4f, "#FFE600", true),
            ParametricEqBand("highMid", "Vocal", 1200f, 1.1f, 1.2f, "#00F0FF", true),
            ParametricEqBand("highs", "Air", 6500f, 1.2f, 1.0f, "#C04DFF", true),
        )
    }
}
