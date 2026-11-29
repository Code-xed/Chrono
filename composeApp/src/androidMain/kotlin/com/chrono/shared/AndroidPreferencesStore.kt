package com.chrono.shared

import android.content.Context
import com.chrono.visualizer.model.ConfigNormalizer
import com.chrono.visualizer.model.PlayerControlsTheme
import com.chrono.visualizer.model.VisualizerConfig
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

class AndroidPreferencesStore(context: Context) : ChronoPreferencesStore {

    private val prefs = context.getSharedPreferences("chrono_studio_prefs_v1", Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    override fun loadVisualizerConfig(): VisualizerConfig? {
        val raw = prefs.getString(KEY_ACTIVE_CONFIG, null) ?: return null
        return when (val res = ConfigNormalizer.importFromJson(raw, VisualizerConfig())) {
            is ConfigNormalizer.ImportResult.Success -> res.config
            is ConfigNormalizer.ImportResult.Error -> null
        }
    }

    override fun saveVisualizerConfig(config: VisualizerConfig) {
        prefs.edit().putString(KEY_ACTIVE_CONFIG, ConfigNormalizer.exportToJson(config)).apply()
    }

    override fun loadCustomPresets(): List<VisualizerConfig> {
        val raw = prefs.getString(KEY_CUSTOM_PRESETS, null) ?: return emptyList()
        return runCatching {
            val arr = json.parseToJsonElement(raw) as? JsonArray ?: return emptyList()
            arr.mapNotNull { el ->
                (el as? JsonObject)?.let { ConfigNormalizer.normalizeObject(it, VisualizerConfig()) }
            }
        }.getOrDefault(emptyList())
    }

    override fun saveCustomPresets(presets: List<VisualizerConfig>) {
        prefs.edit().putString(KEY_CUSTOM_PRESETS, json.encodeToString(presets)).apply()
    }

    override fun loadPlayerControlsTheme(): PlayerControlsTheme {
        val raw = prefs.getString(KEY_PLAYER_THEME, null) ?: return PlayerControlsTheme()
        return runCatching {
            json.decodeFromString<PlayerControlsTheme>(raw)
        }.getOrDefault(PlayerControlsTheme())
    }

    override fun savePlayerControlsTheme(theme: PlayerControlsTheme) {
        prefs.edit().putString(KEY_PLAYER_THEME, json.encodeToString(theme)).apply()
    }

    private companion object {
        const val KEY_ACTIVE_CONFIG = "active_visualizer_config"
        const val KEY_CUSTOM_PRESETS = "custom_presets"
        const val KEY_PLAYER_THEME = "player_controls_theme"
    }
}
