package com.chrono.visualizer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chrono.audio.AudioFftFrame
import com.chrono.visualizer.engine.VisualizerEngine
import com.chrono.visualizer.model.BackdropScaleMode
import com.chrono.visualizer.model.BackdropType
import com.chrono.visualizer.model.VisualizerConfig

@Composable
fun VisualizerCanvas(
    config: VisualizerConfig,
    fftFrame: AudioFftFrame,
    centerArtwork: ImageBitmap?,
    customBackdrop: ImageBitmap?,
    maxParticleCap: Int = VisualizerConfig.MAX_PARTICLES,
    onFpsUpdated: (Int) -> Unit,
    onCustomBackdropTransform: ((panXNorm: Float, panYNorm: Float, zoomFactor: Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val engine = remember { VisualizerEngine() }
    var frameTick by remember { mutableStateOf(0L) }
    var dtSeconds by remember { mutableStateOf(0.016f) }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        var fpsFrames = 0
        var fpsAccumNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val deltaNanos = nanos - lastNanos
                    dtSeconds = (deltaNanos / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    fpsFrames++
                    fpsAccumNanos += deltaNanos
                    if (fpsAccumNanos >= 500_000_000L) {
                        val fps = ((fpsFrames * 1_000_000_000L) / fpsAccumNanos).toInt()
                        onFpsUpdated(fps)
                        fpsFrames = 0
                        fpsAccumNanos = 0L
                    }
                }
                lastNanos = nanos
                frameTick = nanos
            }
        }
    }

    val allowCustomGesture = config.bgScaleMode == BackdropScaleMode.CUSTOM &&
        (config.bgType == BackdropType.CUSTOM || config.artworkAsBackdrop) &&
        onCustomBackdropTransform != null

    val effectiveCap = when (config.renderScale) {
        com.chrono.visualizer.model.RenderScale.ONE_X -> minOf(maxParticleCap, 600)
        com.chrono.visualizer.model.RenderScale.ONE_FIVE_X -> minOf(maxParticleCap, 1000)
        com.chrono.visualizer.model.RenderScale.TWO_X -> maxParticleCap
        com.chrono.visualizer.model.RenderScale.AUTO -> maxParticleCap
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (allowCustomGesture) {
                    Modifier.pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            onCustomBackdropTransform?.invoke((pan.x / w) * 2f, (pan.y / h) * 2f, zoom)
                        }
                    }
                } else {
                    Modifier
                }
            )
    ) {
        // Layer 0: Optional Muted Loop Video Backdrop
        if (config.bgType == BackdropType.VIDEO && !config.videoBackdropUri.isNullOrBlank()) {
            com.chrono.artwork.VideoBackdropLayer(
                videoUri = config.videoBackdropUri,
                scaleMode = config.bgScaleMode,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (config.bgBlur > 0.5f) Modifier.blur(config.bgBlur.dp) else Modifier)
            )
        }

        // Layer 1: Backdrop with real blur (transparent when VIDEO is active)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(if (config.bgBlur > 0.5f) Modifier.blur(config.bgBlur.dp) else Modifier)
        ) {
            @Suppress("UNUSED_VARIABLE")
            val tick = frameTick
            engine.stepFrame(
                cfg = config,
                fftFrame = fftFrame,
                dtSeconds = dtSeconds
            )
            engine.drawBackdrop(
                scope = this,
                cfg = config,
                centerArtwork = centerArtwork,
                customBackdrop = customBackdrop,
            )
        }

        // Layer 2: Razor-sharp Spectrum, Particles, Shockwaves & Emblem
        Canvas(modifier = Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE")
            val tick = frameTick
            engine.drawForeground(
                scope = this,
                cfg = config,
                centerArtwork = centerArtwork,
                maxParticleCap = effectiveCap,
            )
        }
    }
}

@Composable
fun TopHudBar(
    visible: Boolean,
    trackTitle: String,
    trackArtist: String,
    isPlaying: Boolean,
    presetName: String,
    fps: Int,
    inspectorOpen: Boolean,
    playerTheme: com.chrono.visualizer.model.PlayerControlsTheme,
    onOpenLibrary: () -> Unit,
    onToggleZen: () -> Unit,
    onToggleInspector: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fgColor = parseFlexibleColor(playerTheme.foregroundColor)
    val bgColor = parseFlexibleColor(playerTheme.backgroundColor)
    val iconColor = parseFlexibleColor(playerTheme.iconColor)
    val btnContainerColor = parseFlexibleColor(playerTheme.buttonContainerColor)
    val accentColor = parseFlexibleColor(playerTheme.accentColor)

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Track & Preset status pill
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(50))
                    .background(bgColor)
                    .border(1.dp, fgColor.copy(alpha = 0.14f), RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (isPlaying) Color(0xFF10B981) else fgColor.copy(alpha = 0.4f))
                )
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = trackTitle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = fgColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$trackArtist • $presetName",
                        fontSize = 10.sp,
                        color = fgColor.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "$fps FPS",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Right: Action pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenLibrary,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(btnContainerColor)
                        .border(1.dp, fgColor.copy(alpha = 0.14f), CircleShape)
                ) {
                    Icon(Icons.Default.LibraryMusic, contentDescription = "Music Library", tint = iconColor, modifier = Modifier.size(18.dp))
                }

                IconButton(
                    onClick = onToggleZen,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(btnContainerColor)
                        .border(1.dp, fgColor.copy(alpha = 0.14f), CircleShape)
                ) {
                    Icon(Icons.Default.VisibilityOff, contentDescription = "Zen Mode", tint = iconColor.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (inspectorOpen) accentColor.copy(alpha = 0.24f)
                            else btnContainerColor
                        )
                        .border(
                            1.dp,
                            if (inspectorOpen) accentColor.copy(alpha = 0.7f) else fgColor.copy(alpha = 0.14f),
                            RoundedCornerShape(50)
                        )
                        .clickable(onClick = onToggleInspector)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Tune, contentDescription = "Studio Inspector", tint = iconColor, modifier = Modifier.size(16.dp))
                    Text("Studio", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fgColor)
                }
            }
        }
    }
}

@Composable
fun ZenRestoreButton(
    visible: Boolean,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF070A14).copy(alpha = 0.72f))
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                .clickable(onClick = onRestore)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Default.Visibility, contentDescription = "Show HUD", tint = Color.White, modifier = Modifier.size(16.dp))
            Text("Show HUD", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
    }
}
