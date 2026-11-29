package com.chrono.visualizer.model

import kotlinx.serialization.Serializable

/**
 * Configurable colors for music player controls.
 * Backgrounds and button containers default to TRANSPARENT (#00000000).
 */
@Serializable
data class PlayerControlsTheme(
    val foregroundColor: String = "#F8FAFC",
    val backgroundColor: String = "#00000000",
    val iconColor: String = "#FFFFFF",
    val buttonContainerColor: String = "#00000000",
    val accentColor: String = "#22D3EE",
)
