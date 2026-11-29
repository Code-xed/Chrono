package com.chrono.artwork

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.chrono.visualizer.model.BackdropScaleMode

@Composable
expect fun VideoBackdropLayer(
    videoUri: String,
    scaleMode: BackdropScaleMode,
    modifier: Modifier = Modifier,
)
