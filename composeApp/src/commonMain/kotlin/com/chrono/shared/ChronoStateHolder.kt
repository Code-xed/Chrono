package com.chrono.shared

import androidx.compose.ui.graphics.ImageBitmap
import com.chrono.artwork.AnimatedArtworkService
import com.chrono.artwork.AnimatedArtworkStatus
import com.chrono.audio.AudioFftSource
import com.chrono.library.AudioTrack
import com.chrono.library.MusicLibraryRepository
import com.chrono.playback.PlaybackController
import com.chrono.playback.PlaybackState
import com.chrono.visualizer.model.BuiltinPresets
import com.chrono.visualizer.model.ConfigNormalizer
import com.chrono.visualizer.model.ParametricEqBand
import com.chrono.visualizer.model.PlayerControlsTheme
import com.chrono.visualizer.model.VisualizerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ChronoDestination {
    VISUALIZER,
    LIBRARY,
    NOW_PLAYING,
}

enum class InspectorCategory(val label: String) {
    GENERAL("General"),
    RENDERING("Rendering"),
    AUDIO_RESPONSE("Audio"),
    AUDIO_BANDS("Bands"),
    MODULATION("Matrix"),
    COLORS("Colors"),
    EMBLEM("Emblem"),
    PARTICLES("Particles"),
    BACKGROUND("Scene"),
    SAFETY("Safety"),
    PLAYER_CONTROLS("Player"),
}

data class LibraryUiState(
    val tracks: List<AudioTrack> = emptyList(),
    val isScanning: Boolean = false,
    val hasStoragePermission: Boolean = false,
    val searchQuery: String = "",
    val errorMessage: String? = null,
)

class ChronoStateHolder(
    private val libraryRepository: MusicLibraryRepository,
    val playbackController: PlaybackController,
    val fftSource: AudioFftSource,
    private val preferencesStore: ChronoPreferencesStore,
    private val animatedArtworkService: AnimatedArtworkService,
    private val artworkLoader: suspend (String?) -> ImageBitmap?,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val animatedArtworkStatus: StateFlow<AnimatedArtworkStatus> = animatedArtworkService.status

    private val _destination = MutableStateFlow(ChronoDestination.VISUALIZER)
    val destination: StateFlow<ChronoDestination> = _destination.asStateFlow()

    private val _libraryState = MutableStateFlow(LibraryUiState())
    val libraryState: StateFlow<LibraryUiState> = _libraryState.asStateFlow()

    val playbackState: StateFlow<PlaybackState> = playbackController.state

    private val _visualizerConfig = MutableStateFlow(
        preferencesStore.loadVisualizerConfig() ?: BuiltinPresets.all.first()
    )
    val visualizerConfig: StateFlow<VisualizerConfig> = _visualizerConfig.asStateFlow()

    private val _customPresets = MutableStateFlow(preferencesStore.loadCustomPresets())
    val customPresets: StateFlow<List<VisualizerConfig>> = _customPresets.asStateFlow()

    private val _playerControlsTheme = MutableStateFlow(preferencesStore.loadPlayerControlsTheme())
    val playerControlsTheme: StateFlow<PlayerControlsTheme> = _playerControlsTheme.asStateFlow()

    private val _inspectorOpen = MutableStateFlow(false)
    val inspectorOpen: StateFlow<Boolean> = _inspectorOpen.asStateFlow()

    private val _activeCategory = MutableStateFlow(InspectorCategory.GENERAL)
    val activeCategory: StateFlow<InspectorCategory> = _activeCategory.asStateFlow()

    private val _selectedEqBandIndex = MutableStateFlow(0)
    val selectedEqBandIndex: StateFlow<Int> = _selectedEqBandIndex.asStateFlow()

    private val _zenMode = MutableStateFlow(false)
    val zenMode: StateFlow<Boolean> = _zenMode.asStateFlow()

    private val _currentArtwork = MutableStateFlow<ImageBitmap?>(null)
    val currentArtwork: StateFlow<ImageBitmap?> = _currentArtwork.asStateFlow()

    private val _customLogo = MutableStateFlow<ImageBitmap?>(null)
    val customLogo: StateFlow<ImageBitmap?> = _customLogo.asStateFlow()

    private val _customBackdrop = MutableStateFlow<ImageBitmap?>(null)
    val customBackdrop: StateFlow<ImageBitmap?> = _customBackdrop.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _simpleMode = MutableStateFlow(false)
    val simpleMode: StateFlow<Boolean> = _simpleMode.asStateFlow()

    private val _maxParticleCap = MutableStateFlow(VisualizerConfig.MAX_PARTICLES)
    val maxParticleCap: StateFlow<Int> = _maxParticleCap.asStateFlow()

    private val undoStack = ArrayDeque<VisualizerConfig>()
    private val redoStack = ArrayDeque<VisualizerConfig>()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private var lastArtworkUri: String? = null
    private var lastSessionId: Int = 0
    private var fallbackNonVideoBgType = com.chrono.visualizer.model.BackdropType.TWILIGHT

    init {
        val initialBg = _visualizerConfig.value.bgType
        if (initialBg != com.chrono.visualizer.model.BackdropType.VIDEO) {
            fallbackNonVideoBgType = initialBg
        }
        scope.launch {
            playbackController.state.collect { state ->
                if (state.audioSessionId != 0 && state.audioSessionId != lastSessionId) {
                    lastSessionId = state.audioSessionId
                    fftSource.attachToSession(state.audioSessionId)
                }
                fftSource.setEnabled(state.isPlaying)

                val artUri = state.currentTrack?.artworkUri
                if (artUri != lastArtworkUri) {
                    lastArtworkUri = artUri
                    val art = artworkLoader(artUri)
                    _currentArtwork.value = art
                    if (art != null && _visualizerConfig.value.adaptiveArtworkPalette) {
                        applyAdaptivePaletteFrom(art)
                    }
                    if (_visualizerConfig.value.autoFetchAnimatedArtwork && state.currentTrack != null) {
                        fetchAnimatedArtworkForTrack(
                            artist = state.currentTrack.artist,
                            album = state.currentTrack.album,
                            clearOnMissing = true,
                        )
                    }
                }
            }
        }
    }

    fun navigateTo(dest: ChronoDestination) {
        _destination.value = dest
    }

    fun setInspectorOpen(open: Boolean) {
        _inspectorOpen.value = open
    }

    fun setActiveCategory(category: InspectorCategory) {
        _activeCategory.value = category
    }

    fun setSelectedEqBandIndex(idx: Int) {
        _selectedEqBandIndex.value = idx.coerceIn(0, 4)
    }

    fun setZenMode(zen: Boolean) {
        _zenMode.value = zen
    }

    fun showToast(message: String?) {
        _toastMessage.value = message
    }

    fun setCustomLogo(bitmap: ImageBitmap?) {
        _customLogo.value = bitmap
        showToast(if (bitmap != null) "Custom emblem updated" else "Custom emblem cleared")
    }

    fun setCustomBackdrop(bitmap: ImageBitmap?) {
        _customBackdrop.value = bitmap
        if (bitmap != null) {
            updateVisualizerConfig { it.copy(bgType = com.chrono.visualizer.model.BackdropType.CUSTOM) }
            showToast("Custom backdrop applied")
        }
    }

    fun setVideoBackdropUri(uri: String) {
        updateVisualizerConfig {
            it.copy(
                bgType = com.chrono.visualizer.model.BackdropType.VIDEO,
                videoBackdropUri = uri
            )
        }
        showToast("Loop video backdrop applied")
    }

    fun fetchAnimatedArtworkForTrack(
        artist: String,
        album: String,
        clearOnMissing: Boolean = false,
    ) {
        scope.launch {
            animatedArtworkService.fetchForTrack(artist, album)
                .onSuccess { uri -> setVideoBackdropUri(uri) }
                .onFailure { err ->
                    if (clearOnMissing && _visualizerConfig.value.bgType == com.chrono.visualizer.model.BackdropType.VIDEO) {
                        updateVisualizerConfig {
                            it.copy(
                                bgType = fallbackNonVideoBgType,
                                videoBackdropUri = null,
                            )
                        }
                    }
                    showToast(err.message ?: "Animated art unavailable")
                }
        }
    }

    fun fetchAnimatedArtworkByInput(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            val result = if (trimmed.contains("apple.com") || trimmed.all { it.isDigit() }) {
                animatedArtworkService.fetchForAppleMusicUrl(trimmed)
            } else {
                animatedArtworkService.fetchForTrack(artist = "", album = trimmed)
            }
            result
                .onSuccess { uri -> setVideoBackdropUri(uri) }
                .onFailure { err -> showToast(err.message ?: "Animated art unavailable") }
        }
    }

    fun setSimpleMode(simple: Boolean) {
        _simpleMode.value = simple
    }

    fun updateThermalParticleCap(cap: Int) {
        _maxParticleCap.value = cap.coerceIn(120, VisualizerConfig.MAX_PARTICLES)
    }

    private fun pushUndoSnapshot(prev: VisualizerConfig) {
        if (undoStack.lastOrNull() == prev) return
        if (undoStack.size >= 25) undoStack.removeFirst()
        undoStack.addLast(prev)
        redoStack.clear()
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = false
    }

    fun undoConfig() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_visualizerConfig.value)
        _visualizerConfig.value = prev
        preferencesStore.saveVisualizerConfig(prev)
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    fun redoConfig() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_visualizerConfig.value)
        _visualizerConfig.value = next
        preferencesStore.saveVisualizerConfig(next)
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    private fun applyAdaptivePaletteFrom(bitmap: ImageBitmap) {
        val extracted = com.chrono.visualizer.engine.ArtworkPaletteExtractor.extractHexPalette(bitmap) ?: return
        _visualizerConfig.update { cfg ->
            val next = cfg.copy(palette = extracted)
            preferencesStore.saveVisualizerConfig(next)
            next
        }
    }

    fun updateVisualizerConfig(transform: (VisualizerConfig) -> VisualizerConfig) {
        _visualizerConfig.update { prev ->
            val next = transform(prev)
            if (next.bgType != com.chrono.visualizer.model.BackdropType.VIDEO) {
                fallbackNonVideoBgType = next.bgType
            }
            if (next != prev) {
                pushUndoSnapshot(prev)
                preferencesStore.saveVisualizerConfig(next)
                if (!prev.adaptiveArtworkPalette && next.adaptiveArtworkPalette) {
                    _currentArtwork.value?.let { art ->
                        val extracted = com.chrono.visualizer.engine.ArtworkPaletteExtractor.extractHexPalette(art)
                        if (extracted != null) {
                            val withArt = next.copy(palette = extracted)
                            preferencesStore.saveVisualizerConfig(withArt)
                            return@update withArt
                        }
                    }
                }
            }
            next
        }
    }

    fun applyPreset(preset: VisualizerConfig) {
        _visualizerConfig.value = preset
        preferencesStore.saveVisualizerConfig(preset)
        showToast("Preset: ${preset.name}")
    }

    fun updateEqBand(index: Int, transform: (ParametricEqBand) -> ParametricEqBand) {
        updateVisualizerConfig { cfg ->
            val updated = cfg.parametricEQ.mapIndexed { i, band ->
                if (i == index) transform(band) else band
            }
            cfg.copy(parametricEQ = updated)
        }
    }

    fun resetFlatEq() {
        updateVisualizerConfig { cfg ->
            cfg.copy(parametricEQ = cfg.parametricEQ.map { it.copy(gain = 1f, enabled = true) })
        }
        showToast("Parametric EQ flattened")
    }

    fun saveCustomPreset(name: String) {
        val clean = name.trim().ifEmpty { "Custom Studio ${_customPresets.value.size + 1}" }
        val saved = _visualizerConfig.value.copy(
            id = "custom-${clean.lowercase().replace(" ", "-")}-${_customPresets.value.size}",
            name = clean,
            tag = "Custom"
        )
        _customPresets.update { list ->
            val next = listOf(saved) + list
            preferencesStore.saveCustomPresets(next)
            next
        }
        _visualizerConfig.value = saved
        preferencesStore.saveVisualizerConfig(saved)
        showToast("Saved \"$clean\"")
    }

    fun deleteCustomPreset(id: String) {
        _customPresets.update { list ->
            val next = list.filterNot { it.id == id }
            preferencesStore.saveCustomPresets(next)
            next
        }
    }

    fun exportCurrentPresetJson(): String = ConfigNormalizer.exportToJson(_visualizerConfig.value)

    fun importPresetJson(rawJson: String) {
        when (val result = ConfigNormalizer.importFromJson(rawJson, VisualizerConfig())) {
            is ConfigNormalizer.ImportResult.Success -> {
                applyPreset(result.config)
                val warnNote = if (result.warnings.isNotEmpty()) " (${result.warnings.size} fallback)" else ""
                showToast("Imported \"${result.config.name}\"$warnNote")
            }
            is ConfigNormalizer.ImportResult.Error -> {
                showToast("Import failed: ${result.message}")
            }
        }
    }

    fun updatePlayerControlsTheme(transform: (PlayerControlsTheme) -> PlayerControlsTheme) {
        _playerControlsTheme.update { prev ->
            val next = transform(prev)
            preferencesStore.savePlayerControlsTheme(next)
            next
        }
    }

    fun resetPlayerControlsTheme() {
        val def = PlayerControlsTheme()
        _playerControlsTheme.value = def
        preferencesStore.savePlayerControlsTheme(def)
        showToast("Player control colors reset")
    }

    fun onStoragePermissionUpdated(granted: Boolean) {
        _libraryState.update { it.copy(hasStoragePermission = granted) }
        if (granted) {
            scanLibrary()
        }
    }

    fun onAudioRecordPermissionUpdated(granted: Boolean) {
        fftSource.onPermissionUpdated(granted)
    }

    fun updateSearchQuery(query: String) {
        _libraryState.update { it.copy(searchQuery = query) }
    }

    fun scanLibrary() {
        scope.launch {
            _libraryState.update { it.copy(isScanning = true, errorMessage = null) }
            libraryRepository.scanLocalAudio()
                .onSuccess { tracks ->
                    _libraryState.update {
                        it.copy(tracks = tracks, isScanning = false, errorMessage = null)
                    }
                }
                .onFailure { err ->
                    _libraryState.update {
                        it.copy(
                            isScanning = false,
                            errorMessage = err.message ?: "Failed to scan local audio"
                        )
                    }
                }
        }
    }

    fun playFromLibrary(track: AudioTrack) {
        val list = _libraryState.value.tracks
        val idx = list.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        playbackController.playTracks(list, idx)
    }

    fun release() {
        fftSource.release()
        playbackController.release()
    }
}
