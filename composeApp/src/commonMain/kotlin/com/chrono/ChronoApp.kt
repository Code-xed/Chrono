package com.chrono

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chrono.player.ui.LibraryScreen
import com.chrono.player.ui.QueueSheet
import com.chrono.player.ui.TransportDock
import com.chrono.shared.ChronoDestination
import com.chrono.shared.ChronoStateHolder
import com.chrono.visualizer.ui.StudioInspectorDrawer
import com.chrono.visualizer.ui.TopHudBar
import com.chrono.visualizer.ui.VisualizerCanvas
import com.chrono.visualizer.ui.ZenRestoreButton
import kotlinx.coroutines.delay

@Composable
fun ChronoApp(
    stateHolder: ChronoStateHolder,
    onRequestPermissions: () -> Unit,
    onImportJsonFile: () -> Unit,
    onExportJsonFile: () -> Unit,
    onPickEmblemImage: () -> Unit,
    onPickBackdropImage: () -> Unit,
    onPickLoopVideo: () -> Unit,
) {
    val destination by stateHolder.destination.collectAsState()
    val libraryState by stateHolder.libraryState.collectAsState()
    val playbackState by stateHolder.playbackState.collectAsState()
    val config by stateHolder.visualizerConfig.collectAsState()
    val customPresets by stateHolder.customPresets.collectAsState()
    val playerTheme by stateHolder.playerControlsTheme.collectAsState()
    val inspectorOpen by stateHolder.inspectorOpen.collectAsState()
    val activeCategory by stateHolder.activeCategory.collectAsState()
    val selectedEqIdx by stateHolder.selectedEqBandIndex.collectAsState()
    val zenMode by stateHolder.zenMode.collectAsState()
    val fftFrame by stateHolder.fftSource.fftFrame.collectAsState()
    val currentArtwork by stateHolder.currentArtwork.collectAsState()
    val customLogo by stateHolder.customLogo.collectAsState()
    val customBackdrop by stateHolder.customBackdrop.collectAsState()
    val toastMessage by stateHolder.toastMessage.collectAsState()
    val simpleMode by stateHolder.simpleMode.collectAsState()
    val canUndo by stateHolder.canUndo.collectAsState()
    val canRedo by stateHolder.canRedo.collectAsState()
    val maxParticleCap by stateHolder.maxParticleCap.collectAsState()
    val animatedArtworkStatus by stateHolder.animatedArtworkStatus.collectAsState()

    var fps by remember { mutableStateOf(60) }
    var showQueueSheet by remember { mutableStateOf(false) }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(2600L)
            stateHolder.showToast(null)
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF06B6D4),
            secondary = Color(0xFFD946EF),
            background = Color.Black,
            surface = Color(0xFF070A14),
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            // 1. Native Compose Visualizer Canvas
            VisualizerCanvas(
                config = config,
                fftFrame = fftFrame,
                centerArtwork = customLogo ?: if (config.showMusicArtwork) currentArtwork else null,
                customBackdrop = customBackdrop,
                maxParticleCap = maxParticleCap,
                onFpsUpdated = { fps = it },
                onCustomBackdropTransform = { panX, panY, zoom ->
                    stateHolder.updateVisualizerConfig { cfg ->
                        cfg.copy(
                            bgOffsetX = (cfg.bgOffsetX + panX).coerceIn(-1.5f, 1.5f),
                            bgOffsetY = (cfg.bgOffsetY + panY).coerceIn(-1.5f, 1.5f),
                            bgCustomScaleX = (cfg.bgCustomScaleX * zoom).coerceIn(0.2f, 4.0f),
                            bgCustomScaleY = (cfg.bgCustomScaleY * zoom).coerceIn(0.2f, 4.0f),
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // 2. Destination Overlay
            AnimatedContent(
                targetState = destination,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "DestinationTransition"
            ) { dest ->
                when (dest) {
                    ChronoDestination.LIBRARY -> {
                        LibraryScreen(
                            libraryState = libraryState,
                            currentTrackId = playbackState.currentTrack?.id,
                            onBackToVisualizer = { stateHolder.navigateTo(ChronoDestination.VISUALIZER) },
                            onRequestPermissions = onRequestPermissions,
                            onScan = { stateHolder.scanLibrary() },
                            onSearchQueryChange = { stateHolder.updateSearchQuery(it) },
                            onPlayTrack = { track ->
                                stateHolder.playFromLibrary(track)
                                stateHolder.navigateTo(ChronoDestination.VISUALIZER)
                            },
                            onAddToQueue = { track ->
                                stateHolder.playbackController.addToQueue(track)
                                stateHolder.showToast("Added \"${track.title}\" to queue")
                            },
                            modifier = Modifier.safeDrawingPadding()
                        )
                    }

                    ChronoDestination.VISUALIZER, ChronoDestination.NOW_PLAYING -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .safeDrawingPadding()
                        ) {
                            TopHudBar(
                                visible = !zenMode,
                                trackTitle = playbackState.currentTrack?.title ?: "No Track Selected",
                                trackArtist = playbackState.currentTrack?.artist ?: "Open Library to Play",
                                isPlaying = playbackState.isPlaying,
                                presetName = config.name,
                                fps = fps,
                                inspectorOpen = inspectorOpen,
                                playerTheme = playerTheme,
                                onOpenLibrary = { stateHolder.navigateTo(ChronoDestination.LIBRARY) },
                                onToggleZen = { stateHolder.setZenMode(true) },
                                onToggleInspector = { stateHolder.setInspectorOpen(!inspectorOpen) },
                                modifier = Modifier.align(Alignment.TopCenter)
                            )

                            ZenRestoreButton(
                                visible = zenMode,
                                onRestore = { stateHolder.setZenMode(false) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(14.dp)
                            )

                            StudioInspectorDrawer(
                                visible = !zenMode && inspectorOpen,
                                activeCategory = activeCategory,
                                config = config,
                                customPresets = customPresets,
                                playerTheme = playerTheme,
                                selectedEqIdx = selectedEqIdx,
                                fftMagnitudes = fftFrame.magnitudes,
                                simpleMode = simpleMode,
                                canUndo = canUndo,
                                canRedo = canRedo,
                                onToggleSimpleMode = { stateHolder.setSimpleMode(it) },
                                onUndo = { stateHolder.undoConfig() },
                                onRedo = { stateHolder.redoConfig() },
                                onClose = { stateHolder.setInspectorOpen(false) },
                                onSelectCategory = { stateHolder.setActiveCategory(it) },
                                onApplyPreset = { stateHolder.applyPreset(it) },
                                onSaveCustomPreset = { stateHolder.saveCustomPreset(it) },
                                onDeleteCustomPreset = { stateHolder.deleteCustomPreset(it) },
                                onImportJsonFile = onImportJsonFile,
                                onExportJsonFile = onExportJsonFile,
                                onPickEmblemImage = onPickEmblemImage,
                                onClearEmblemImage = { stateHolder.setCustomLogo(null) },
                                onPickBackdropImage = onPickBackdropImage,
                                onPickLoopVideo = onPickLoopVideo,
                                animatedArtworkStatus = animatedArtworkStatus,
                                onFetchAnimatedArtworkForTrack = {
                                    val t = playbackState.currentTrack
                                    if (t != null) {
                                        stateHolder.fetchAnimatedArtworkForTrack(t.artist, t.album)
                                    } else {
                                        stateHolder.showToast("Play a track first or enter an album/URL")
                                    }
                                },
                                onFetchAnimatedArtworkByInput = { query ->
                                    stateHolder.fetchAnimatedArtworkByInput(query)
                                },
                                onUpdateConfig = { stateHolder.updateVisualizerConfig(it) },
                                onSelectEqBand = { stateHolder.setSelectedEqBandIndex(it) },
                                onUpdateEqBand = { idx, fn -> stateHolder.updateEqBand(idx, fn) },
                                onResetFlatEq = { stateHolder.resetFlatEq() },
                                onUpdatePlayerTheme = { stateHolder.updatePlayerControlsTheme(it) },
                                onResetPlayerTheme = { stateHolder.resetPlayerControlsTheme() },
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(top = 64.dp, end = 12.dp, bottom = 126.dp)
                            )
                        }
                    }
                }
            }

            // 3. Persistent Bottom Transport Dock
            TransportDock(
                visible = !zenMode,
                playbackState = playbackState,
                playerTheme = playerTheme,
                onTogglePlayPause = { stateHolder.playbackController.togglePlayPause() },
                onPrevious = { stateHolder.playbackController.previous() },
                onNext = { stateHolder.playbackController.next() },
                onSeek = { pos -> stateHolder.playbackController.seekTo(pos) },
                onToggleShuffle = { stateHolder.playbackController.toggleShuffle() },
                onCycleRepeat = { stateHolder.playbackController.cycleRepeatMode() },
                onToggleMute = { stateHolder.playbackController.setMuted(!playbackState.isMuted) },
                onVolumeChange = { vol -> stateHolder.playbackController.setVolume(vol) },
                onOpenQueue = { showQueueSheet = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .safeDrawingPadding()
            )

            // 4. Toast Banner
            if (toastMessage != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .safeDrawingPadding()
                        .padding(top = 64.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF0F172A).copy(alpha = 0.92f))
                        .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.5f), RoundedCornerShape(50))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(toastMessage.orEmpty(), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White)
                }
            }

            // 5. Queue Bottom Sheet
            if (showQueueSheet) {
                QueueSheet(
                    queue = playbackState.queue,
                    currentIndex = playbackState.currentIndex,
                    onDismiss = { showQueueSheet = false },
                    onSelectIndex = { idx ->
                        stateHolder.playbackController.playTracks(playbackState.queue, idx)
                        showQueueSheet = false
                    },
                    onRemoveIndex = { idx ->
                        stateHolder.playbackController.removeFromQueue(idx)
                    }
                )
            }
        }
    }
}
