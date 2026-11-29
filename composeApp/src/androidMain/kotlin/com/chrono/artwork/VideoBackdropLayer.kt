package com.chrono.artwork

import android.net.Uri
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.chrono.R
import com.chrono.visualizer.model.BackdropScaleMode

@OptIn(UnstableApi::class)
@Composable
actual fun VideoBackdropLayer(
    videoUri: String,
    scaleMode: BackdropScaleMode,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val player = remember {
        ExoPlayer.Builder(context)
            // Never request audio focus so background music playback continues uninterrupted
            .setAudioAttributes(AudioAttributes.DEFAULT, false)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                volume = 0f
                playWhenReady = true
            }
    }

    LaunchedEffect(videoUri) {
        runCatching {
            player.setMediaItem(MediaItem.fromUri(Uri.parse(videoUri)))
            player.prepare()
            player.playWhenReady = true
            player.play()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            player.release()
        }
    }

    val resizeMode = when (scaleMode) {
        BackdropScaleMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        BackdropScaleMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        BackdropScaleMode.ZOOM, BackdropScaleMode.CUSTOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val view = LayoutInflater.from(ctx).inflate(R.layout.video_backdrop_player, null) as PlayerView
            view.apply {
                useController = false
                this.player = player
                this.resizeMode = resizeMode
            }
        },
        update = { view ->
            if (view.player !== player) {
                view.player = player
            }
            view.resizeMode = resizeMode
        }
    )
}
