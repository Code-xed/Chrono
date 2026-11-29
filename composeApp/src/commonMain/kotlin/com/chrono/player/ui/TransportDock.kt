package com.chrono.player.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chrono.playback.PlaybackState
import com.chrono.playback.RepeatMode
import com.chrono.visualizer.engine.VisualizerMath
import com.chrono.visualizer.model.PlayerControlsTheme
import com.chrono.visualizer.ui.parseFlexibleColor

@Composable
fun TransportDock(
    visible: Boolean,
    playbackState: PlaybackState,
    playerTheme: PlayerControlsTheme,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleMute: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fgColor = parseFlexibleColor(playerTheme.foregroundColor)
    val bgColor = parseFlexibleColor(playerTheme.backgroundColor)
    val iconColor = parseFlexibleColor(playerTheme.iconColor)
    val btnContainerColor = parseFlexibleColor(playerTheme.buttonContainerColor)
    val accentColor = parseFlexibleColor(playerTheme.accentColor)

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(bgColor)
                .border(1.dp, fgColor.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Seek Bar Row
            val duration = playbackState.durationMs.coerceAtLeast(1L)
            val pos = playbackState.positionMs.coerceIn(0L, duration)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = VisualizerMath.formatTime(pos / 1000f),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = fgColor.copy(alpha = 0.72f)
                )
                Slider(
                    value = pos.toFloat() / duration.toFloat(),
                    onValueChange = { frac -> onSeek((frac * duration).toLong()) },
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = accentColor,
                        activeTrackColor = accentColor,
                        inactiveTrackColor = fgColor.copy(alpha = 0.18f)
                    )
                )
                Text(
                    text = VisualizerMath.formatTime(duration / 1000f),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = fgColor.copy(alpha = 0.72f)
                )
            }

            // Main Controls Row (transparent button containers by default)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleShuffle,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(btnContainerColor)
                ) {
                    Icon(
                        Icons.Default.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (playbackState.shuffleEnabled) accentColor else iconColor.copy(alpha = 0.65f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onPrevious,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(btnContainerColor)
                ) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = iconColor, modifier = Modifier.size(24.dp))
                }

                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(btnContainerColor)
                        .border(1.5.dp, accentColor.copy(alpha = 0.75f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(onClick = onTogglePlayPause) {
                        Icon(
                            imageVector = if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                            tint = iconColor,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onNext,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(btnContainerColor)
                ) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = iconColor, modifier = Modifier.size(24.dp))
                }

                IconButton(
                    onClick = onCycleRepeat,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(btnContainerColor)
                ) {
                    Icon(
                        imageVector = if (playbackState.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        contentDescription = "Repeat Mode",
                        tint = if (playbackState.repeatMode != RepeatMode.OFF) accentColor else iconColor.copy(alpha = 0.65f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(btnContainerColor)
                    ) {
                        Icon(
                            imageVector = if (playbackState.isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                            contentDescription = "Mute",
                            tint = if (playbackState.isMuted) Color(0xFFF43F5E) else iconColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Slider(
                        value = if (playbackState.isMuted) 0f else playbackState.volume,
                        onValueChange = onVolumeChange,
                        modifier = Modifier.size(width = 60.dp, height = 24.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = fgColor,
                            activeTrackColor = accentColor,
                            inactiveTrackColor = fgColor.copy(alpha = 0.18f)
                        )
                    )
                }

                IconButton(
                    onClick = onOpenQueue,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(btnContainerColor)
                ) {
                    Icon(Icons.Default.QueueMusic, contentDescription = "Queue", tint = iconColor.copy(alpha = 0.85f), modifier = Modifier.size(19.dp))
                }
            }
        }
    }
}
