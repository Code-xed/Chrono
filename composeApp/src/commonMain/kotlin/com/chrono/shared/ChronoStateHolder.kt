package com.chrono.shared

import androidx.compose.ui.graphics.ImageBitmap
import com.chrono.audio.AudioFftSource
import com.chrono.library.AudioTrack
import com.chrono.library.MusicLibraryRepository
import com.chrono.playback.PlaybackController
import com.chrono.playback.PlaybackState
import com.chrono.visualizer.model.BuiltinPresets
import com.chrono.visualizer.model.ParametricEqBand
import com.chrono.visualizer.model.VisualizerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class ChronoDestination {
    VISUALIZER,
    LIBRARY,
    NOW_PLAYING,
}

enum class InspectorTab(val label: String) {
    PRESETS("Presets"),
    LAYERS("Layers"),
    IMPACT("EQ / Hit"),
    PARTICLES("Atom"),
    BACKDROP("Scene"),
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
    private val artworkLoader: suspend (String?) -> ImageBitmap?,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val _destination = MutableStateFlow(ChronoDestination.VISUALIZER)
    val destination: StateFlow<ChronoDestination> = _destination.asStateFlow()

    private val _libraryState = MutableStateFlow(LibraryUiState())
    val libraryState: StateFlow<LibraryUiState> = _libraryState.asStateFlow()

    val playbackState: StateFlow<PlaybackState> = playbackController.state

    private val _visualizerConfig = MutableStateFlow(BuiltinPresets.all.first())
    val visualizerConfig: StateFlow<VisualizerConfig> = _visualizerConfig.asStateFlow()

    private val _customPresets = MutableStateFlow<List<VisualizerConfig>>(emptyList())
    val customPresets: StateFlow<List<VisualizerConfig>> = _customPresets.asStateFlow()

    private val _inspectorOpen = MutableStateFlow(false)
    val inspectorOpen: StateFlow<Boolean> = _inspectorOpen.asStateFlow()

    private val _activeInspectorTab = MutableStateFlow(InspectorTab.PRESETS)
    val activeInspectorTab: StateFlow<InspectorTab> = _activeInspectorTab.asStateFlow()

    private val _selectedEqBandIndex = MutableStateFlow(0)
    val selectedEqBandIndex: StateFlow<Int> = _selectedEqBandIndex.asStateFlow()

    private val _zenMode = MutableStateFlow(false)
    val zenMode: StateFlow<Boolean> = _zenMode.asStateFlow()

    private val _currentArtwork = MutableStateFlow<ImageBitmap?>(null)
    val currentArtwork: StateFlow<ImageBitmap?> = _currentArtwork.asStateFlow()

    private val _customBackdrop = MutableStateFlow<ImageBitmap?>(null)
    val customBackdrop: StateFlow<ImageBitmap?> = _customBackdrop.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private var lastArtworkUri: String? = null
    private var lastSessionId: Int = 0

    init {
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
                    _currentArtwork.value = artworkLoader(artUri)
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

    fun setActiveInspectorTab(tab: InspectorTab) {
        _activeInspectorTab.value = tab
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

    fun updateVisualizerConfig(transform: (VisualizerConfig) -> VisualizerConfig) {
        _visualizerConfig.update(transform)
    }

    fun applyPreset(preset: VisualizerConfig) {
        _visualizerConfig.value = preset
        showToast("Preset: ${preset.name}")
    }

    fun updateEqBand(index: Int, transform: (ParametricEqBand) -> ParametricEqBand) {
        _visualizerConfig.update { cfg ->
            val updated = cfg.parametricEQ.mapIndexed { i, band ->
                if (i == index) transform(band) else band
            }
            cfg.copy(parametricEQ = updated)
        }
    }

    fun resetFlatEq() {
        _visualizerConfig.update { cfg ->
            cfg.copy(
                parametricEQ = cfg.parametricEQ.map { it.copy(gain = 1f, enabled = true) }
            )
        }
        showToast("Parametric EQ flattened")
    }

    fun saveCustomPreset(name: String) {
        val clean = name.trim().ifEmpty { "Custom Studio ${customPresets.value.size + 1}" }
        val saved = _visualizerConfig.value.copy(
            id = "custom-${clean.lowercase().replace(" ", "-")}-${_customPresets.value.size}",
            name = clean,
            tag = "Custom"
        )
        _customPresets.update { listOf(saved) + it }
        _visualizerConfig.value = saved
        showToast("Saved \"$clean\"")
    }

    fun deleteCustomPreset(id: String) {
        _customPresets.update { list -> list.filterNot { it.id == id } }
    }

    fun exportCurrentPresetJson(): String {
        return json.encodeToString(_visualizerConfig.value)
    }

    fun importPresetJson(rawJson: String) {
        runCatching {
            val parsed = json.decodeFromString<VisualizerConfig>(rawJson)
            applyPreset(parsed)
        }.onFailure {
            showToast("Invalid preset JSON")
        }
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
