package com.chrono.shared

import com.chrono.visualizer.model.PlayerControlsTheme
import com.chrono.visualizer.model.VisualizerConfig

interface ChronoPreferencesStore {
    fun loadVisualizerConfig(): VisualizerConfig?
    fun saveVisualizerConfig(config: VisualizerConfig)

    fun loadCustomPresets(): List<VisualizerConfig>
    fun saveCustomPresets(presets: List<VisualizerConfig>)

    fun loadPlayerControlsTheme(): PlayerControlsTheme
    fun savePlayerControlsTheme(theme: PlayerControlsTheme)
}
