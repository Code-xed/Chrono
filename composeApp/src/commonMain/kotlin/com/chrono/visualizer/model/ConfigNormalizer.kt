package com.chrono.visualizer.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Tolerant configuration deserializer and migrator compatible with both
 * legacy/current Prism Vite JSON files (e.g. void-precision.json) and Chrono JSON exports.
 */
object ConfigNormalizer {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        prettyPrint = true
        encodeDefaults = true
    }

    sealed class ImportResult {
        data class Success(
            val config: VisualizerConfig,
            val warnings: List<String> = emptyList(),
        ) : ImportResult()

        data class Error(val message: String) : ImportResult()
    }

    fun exportToJson(config: VisualizerConfig): String = json.encodeToString(config)

    fun importFromJson(rawJson: String, base: VisualizerConfig = VisualizerConfig()): ImportResult {
        if (rawJson.isBlank()) {
            return ImportResult.Error("Configuration file is empty.")
        }
        val element = runCatching { json.parseToJsonElement(rawJson) }.getOrElse { err ->
            return ImportResult.Error("Invalid JSON syntax: ${err.message ?: "parse error"}")
        }
        val obj = element as? JsonObject
            ?: return ImportResult.Error("Configuration root must be a JSON object.")

        val warnings = mutableListOf<String>()
        val normalized = normalizeObject(obj, base, warnings)
        return ImportResult.Success(normalized, warnings)
    }

    fun normalizeObject(
        obj: JsonObject,
        base: VisualizerConfig = VisualizerConfig(),
        warnings: MutableList<String> = mutableListOf(),
    ): VisualizerConfig {
        fun str(key: String, default: String): String =
            (obj[key] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: default

        fun flt(key: String, default: Float, min: Float? = null, max: Float? = null): Float {
            val v = (obj[key] as? JsonPrimitive)?.floatOrNull ?: return default
            if (v.isNaN() || v.isInfinite()) return default
            return when {
                min != null && max != null -> v.coerceIn(min, max)
                min != null -> v.coerceAtLeast(min)
                max != null -> v.coerceAtMost(max)
                else -> v
            }
        }

        fun intVal(key: String, default: Int, min: Int? = null, max: Int? = null): Int {
            val prim = obj[key] as? JsonPrimitive ?: return default
            val v = prim.intOrNull ?: prim.floatOrNull?.toInt() ?: return default
            return when {
                min != null && max != null -> v.coerceIn(min, max)
                min != null -> v.coerceAtLeast(min)
                max != null -> v.coerceAtMost(max)
                else -> v
            }
        }

        fun bool(key: String, default: Boolean): Boolean =
            (obj[key] as? JsonPrimitive)?.booleanOrNull ?: default

        fun <T : Enum<T>> enumVal(key: String, default: T, fromId: (String) -> T?, entries: List<T>): T {
            val raw = (obj[key] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return default
            return entries.find { it.name.equals(raw, ignoreCase = true) }
                ?: fromId(raw.lowercase())
                ?: run {
                    warnings += "Unknown $key value '$raw'; kept default."
                    default
                }
        }

        // Palette (preserve at least 8 valid hex colors, falling back per slot)
        val rawPalette = (obj["palette"] as? JsonArray)?.mapNotNull {
            (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content
        }
        val palette = if (!rawPalette.isNullOrEmpty()) {
            List(8) { idx -> rawPalette.getOrElse(idx) { base.palette[idx % base.palette.size] } }
        } else {
            base.palette
        }

        // Parametric EQ + Legacy Prism `bandGains: { sub, bass, lowMid, highMid, highs }` migration
        val parametricEQ = parseParametricEq(obj, base.parametricEQ)

        return base.copy(
            schemaVersion = VisualizerConfig.CURRENT_SCHEMA_VERSION,
            id = str("id", base.id),
            name = str("name", base.name),
            tag = str("tag", base.tag),
            renderMode = enumVal("renderMode", base.renderMode, { id -> RenderMode.entries.find { it.id == id } }, RenderMode.entries),
            symmetry = intVal("symmetry", base.symmetry, 1, 16),
            mirrorSymmetry = bool("mirrorSymmetry", base.mirrorSymmetry),
            baseRadiusPct = flt("baseRadiusPct", base.baseRadiusPct, 0.08f, 0.45f),
            waveAmplitude = flt("waveAmplitude", base.waveAmplitude, 0.10f, 3.00f),
            noiseGate = flt("noiseGate", base.noiseGate, 0.0f, 0.65f),
            peakFocus = flt("peakFocus", base.peakFocus, 0.30f, 4.50f),
            spatialSmoothness = intVal("spatialSmoothness", base.spatialSmoothness, 0, 5),
            arcSpan = flt("arcSpan", base.arcSpan, 0.15f, 1.00f),
            arcOffset = flt("arcOffset", base.arcOffset, -180f, 180f),
            freqMinHz = flt("freqMinHz", base.freqMinHz, 20f, 1000f),
            freqMaxHz = flt("freqMaxHz", base.freqMaxHz, 2000f, 16000f),
            curveTension = flt("curveTension", base.curveTension, 0.0f, 0.85f),
            strokeWidth = flt("strokeWidth", base.strokeWidth, 0.4f, 8.0f),
            layerCount = intVal("layerCount", base.layerCount, 1, VisualizerConfig.MAX_LAYERS),
            layerSpread = flt("layerSpread", base.layerSpread, 0.0f, 1.5f),
            layerDecayLag = flt("layerDecayLag", base.layerDecayLag, 0.0f, 0.98f),
            glowIntensity = flt("glowIntensity", base.glowIntensity, 0.0f, 2.0f),
            autoRotate = flt("autoRotate", base.autoRotate, -2.0f, 2.0f),
            bassRotateBoost = flt("bassRotateBoost", base.bassRotateBoost, 0.0f, 2.5f),
            palette = palette,
            emblemStyle = enumVal("emblemStyle", base.emblemStyle, { id -> EmblemStyle.entries.find { it.id == id } }, EmblemStyle.entries),
            emblemCircularCrop = bool("emblemCircularCrop", base.emblemCircularCrop),
            emblemGlowBorder = bool("emblemGlowBorder", base.emblemGlowBorder),
            showMusicArtwork = bool("showMusicArtwork", base.showMusicArtwork),
            spatialRouting = enumVal("spatialRouting", base.spatialRouting, { id -> SpatialRouting.entries.find { it.id == id } }, SpatialRouting.entries),
            parametricEQ = parametricEQ,
            punchExponent = flt("punchExponent", base.punchExponent, 0.4f, 3.5f),
            attackSpeed = flt("attackSpeed", base.attackSpeed, 0.05f, 1.0f),
            decaySpeed = flt("decaySpeed", base.decaySpeed, 0.02f, 0.9f),
            shakeIntensity = flt("shakeIntensity", base.shakeIntensity, 0.0f, 2.5f),
            bassZoom = flt("bassZoom", base.bassZoom, 0.0f, 2.5f),
            chromaticPulse = flt("chromaticPulse", base.chromaticPulse, 0.0f, 2.5f),
            shockwaves = bool("shockwaves", base.shockwaves),
            particleCount = intVal("particleCount", base.particleCount, 0, VisualizerConfig.MAX_PARTICLES),
            particleEmitter = enumVal("particleEmitter", base.particleEmitter, { id -> ParticleEmitter.entries.find { it.id == id } }, ParticleEmitter.entries),
            particleShape = enumVal("particleShape", base.particleShape, { id -> ParticleShape.entries.find { it.id == id } }, ParticleShape.entries),
            particleSizeMin = flt("particleSizeMin", base.particleSizeMin, 0.5f, 20f),
            particleSizeMax = flt("particleSizeMax", base.particleSizeMax, 1.0f, 40f),
            particleOpacity = flt("particleOpacity", base.particleOpacity, 0.05f, 1.0f),
            particleTrail = flt("particleTrail", base.particleTrail, 0.0f, 0.95f),
            particleBaseSpeed = flt("particleBaseSpeed", base.particleBaseSpeed, 0.05f, 4.0f),
            particleBassSurge = flt("particleBassSurge", base.particleBassSurge, 0.0f, 6.0f),
            particleGravityX = flt("particleGravityX", base.particleGravityX, -2.0f, 2.0f),
            particleGravityY = flt("particleGravityY", base.particleGravityY, -2.0f, 2.0f),
            particleTurbulence = flt("particleTurbulence", base.particleTurbulence, 0.0f, 3.0f),
            particleDrag = flt("particleDrag", base.particleDrag, 0.85f, 1.0f),
            particleSpin = flt("particleSpin", base.particleSpin, -3.0f, 3.0f),
            particleLifespan = flt("particleLifespan", base.particleLifespan, 0.3f, 8.0f),
            particleColorMode = enumVal("particleColorMode", base.particleColorMode, { id -> ParticleColorMode.entries.find { it.id == id } }, ParticleColorMode.entries),
            particleDualA = str("particleDualA", base.particleDualA),
            particleDualB = str("particleDualB", base.particleDualB),
            particleBassSizePulse = bool("particleBassSizePulse", base.particleBassSizePulse),
            particleBeatFlash = bool("particleBeatFlash", base.particleBeatFlash),
            bgType = enumVal("bgType", base.bgType, { id -> BackdropType.entries.find { it.id == id } }, BackdropType.entries),
            bgMirror = false,
            bgBlur = flt("bgBlur", base.bgBlur, 0.0f, 24.0f),
            bgVignette = flt("bgVignette", base.bgVignette, 0.0f, 1.0f),
            bgBassZoom = flt("bgBassZoom", base.bgBassZoom, 0.0f, 2.0f),
            bgBassFlash = flt("bgBassFlash", base.bgBassFlash, 0.0f, 1.0f),
            bgScaleMode = enumVal("bgScaleMode", base.bgScaleMode, { id -> BackdropScaleMode.entries.find { it.id == id } }, BackdropScaleMode.entries),
            bgEffectMode = enumVal("bgEffectMode", base.bgEffectMode, { id -> BackdropEffectMode.entries.find { it.id == id } }, BackdropEffectMode.entries),
            bgOffsetX = flt("bgOffsetX", base.bgOffsetX, -1.5f, 1.5f),
            bgOffsetY = flt("bgOffsetY", base.bgOffsetY, -1.5f, 1.5f),
            bgCustomScaleX = flt("bgCustomScaleX", base.bgCustomScaleX, 0.2f, 4.0f),
            bgCustomScaleY = flt("bgCustomScaleY", base.bgCustomScaleY, 0.2f, 4.0f),
            artworkAsBackdrop = bool("artworkAsBackdrop", base.artworkAsBackdrop),
            videoBackdropUri = (obj["videoBackdropUri"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: base.videoBackdropUri,
            autoFetchAnimatedArtwork = bool("autoFetchAnimatedArtwork", base.autoFetchAnimatedArtwork),
            renderScale = enumVal("renderScale", base.renderScale, { id -> RenderScale.entries.find { it.id == id } }, RenderScale.entries),
            modulationRoutes = parseModulationRoutes(obj, base.modulationRoutes),
            safetyLimiterEnabled = bool("safetyLimiterEnabled", base.safetyLimiterEnabled),
            reduceMotion = bool("reduceMotion", base.reduceMotion),
            adaptiveArtworkPalette = bool("adaptiveArtworkPalette", base.adaptiveArtworkPalette),
        )
    }

    private fun parseModulationRoutes(
        obj: JsonObject,
        defaultRoutes: List<ModulationRoute>,
    ): List<ModulationRoute> {
        val arr = obj["modulationRoutes"] as? JsonArray ?: return defaultRoutes
        return arr.mapIndexedNotNull { idx, el ->
            val r = el as? JsonObject ?: return@mapIndexedNotNull null
            val id = (r["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: "route-$idx"
            val srcName = (r["source"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            val tgtName = (r["target"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            val crvName = (r["curve"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            val source = ModSource.entries.find { it.name.equals(srcName, ignoreCase = true) } ?: ModSource.BASS
            val target = ModTarget.entries.find { it.name.equals(tgtName, ignoreCase = true) } ?: ModTarget.AMPLITUDE
            val curve = ModCurve.entries.find { it.name.equals(crvName, ignoreCase = true) } ?: ModCurve.LINEAR
            val amount = (r["amount"] as? JsonPrimitive)?.floatOrNull?.coerceIn(-2f, 2f) ?: 0.35f
            val offset = (r["offset"] as? JsonPrimitive)?.floatOrNull?.coerceIn(-1f, 1f) ?: 0f
            val invert = (r["invert"] as? JsonPrimitive)?.booleanOrNull ?: false
            val enabled = (r["enabled"] as? JsonPrimitive)?.booleanOrNull ?: true
            ModulationRoute(id = id, source = source, target = target, curve = curve, amount = amount, offset = offset, invert = invert, enabled = enabled)
        }
    }

    private fun parseParametricEq(
        obj: JsonObject,
        defaultBands: List<ParametricEqBand>,
    ): List<ParametricEqBand> {
        val defaults = defaultBands.ifEmpty { VisualizerConfig.DEFAULT_PARAMETRIC_EQ }
        val eqArr = obj["parametricEQ"] as? JsonArray
        if (eqArr != null && eqArr.isNotEmpty()) {
            return defaults.mapIndexed { idx, def ->
                val bandObj = eqArr.getOrNull(idx) as? JsonObject ?: return@mapIndexed def
                val id = (bandObj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: def.id
                val label = (bandObj["label"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: def.label
                val freq = (bandObj["freq"] as? JsonPrimitive)?.floatOrNull?.coerceIn(20f, 16000f) ?: def.freq
                val gain = (bandObj["gain"] as? JsonPrimitive)?.floatOrNull?.coerceIn(0f, 3.0f) ?: def.gain
                val q = (bandObj["q"] as? JsonPrimitive)?.floatOrNull?.coerceIn(0.4f, 4.0f) ?: def.q
                val color = (bandObj["color"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: def.color
                val enabled = (bandObj["enabled"] as? JsonPrimitive)?.booleanOrNull ?: def.enabled
                ParametricEqBand(id = id, label = label, freq = freq, gain = gain, q = q, color = color, enabled = enabled)
            }
        }

        // Legacy Prism Vite `bandGains: { sub, bass, lowMid, highMid, highs }`
        val legacyGains = obj["bandGains"] as? JsonObject
        if (legacyGains != null) {
            return defaults.map { def ->
                val g = (legacyGains[def.id] as? JsonPrimitive)?.floatOrNull?.coerceIn(0f, 3.0f) ?: def.gain
                def.copy(gain = g)
            }
        }

        return defaults
    }
}
