package com.chrono

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import com.chrono.artwork.AndroidAnimatedArtworkService
import com.chrono.audio.Media3AudioProcessorFftSource
import com.chrono.library.AndroidMediaStoreLibraryRepository
import com.chrono.playback.AndroidMedia3PlaybackController
import com.chrono.shared.AndroidPreferencesStore
import com.chrono.shared.ChronoStateHolder
import com.chrono.visualizer.VideoRecorder

class MainActivity : ComponentActivity() {

    private lateinit var stateHolder: ChronoStateHolder
    private var videoRecorder: VideoRecorder? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val audioStorageGranted = results[audioStoragePermission()] == true || hasAudioStoragePermission()
        val recordAudioGranted = results[Manifest.permission.RECORD_AUDIO] == true || hasRecordAudioPermission()
        stateHolder.onStoragePermissionUpdated(audioStorageGranted)
        stateHolder.onAudioRecordPermissionUpdated(recordAudioGranted)
    }

    private val importJsonLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.onSuccess { content ->
            if (content != null) {
                stateHolder.importPresetJson(content)
            } else {
                stateHolder.showToast("Could not read selected file.")
            }
        }.onFailure { err ->
            stateHolder.showToast("Import error: ${err.message ?: "unknown error"}")
        }
    }

    private val exportJsonLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            val payload = stateHolder.exportCurrentPresetJson()
            contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(payload) }
        }.onSuccess {
            stateHolder.showToast("Exported preset JSON")
        }.onFailure { err ->
            stateHolder.showToast("Export failed: ${err.message ?: "unknown error"}")
        }
    }

    private val pickEmblemLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        loadBitmapFromUri(uri)?.let { stateHolder.setCustomLogo(it) }
            ?: stateHolder.showToast("Failed to load emblem image.")
    }

    private val pickBackdropLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        loadBitmapFromUri(uri)?.let { stateHolder.setCustomBackdrop(it) }
            ?: stateHolder.showToast("Failed to load backdrop image.")
    }

    private val pickVideoLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        stateHolder.setVideoBackdropUri(uri.toString())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val libraryRepo = AndroidMediaStoreLibraryRepository(applicationContext)
        val playbackController = AndroidMedia3PlaybackController(applicationContext)
        val fftSource = Media3AudioProcessorFftSource()
        val preferencesStore = AndroidPreferencesStore(applicationContext)
        val animatedArtworkService = AndroidAnimatedArtworkService(applicationContext)

        stateHolder = ChronoStateHolder(
            libraryRepository = libraryRepo,
            playbackController = playbackController,
            fftSource = fftSource,
            preferencesStore = preferencesStore,
            animatedArtworkService = animatedArtworkService,
            artworkLoader = { uri -> libraryRepo.loadArtworkBitmap(uri) },
        )

        syncPermissions()
        if (!hasAudioStoragePermission()) {
            requestAllPermissions()
        }

        setContent {
            ChronoApp(
                stateHolder = stateHolder,
                onRequestPermissions = { requestAllPermissions() },
                onImportJsonFile = {
                    importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                onExportJsonFile = {
                    val fileName = stateHolder.visualizerConfig.value.id.ifBlank { "chrono-preset" } + ".json"
                    exportJsonLauncher.launch(fileName)
                },
                onPickEmblemImage = {
                    pickEmblemLauncher.launch(arrayOf("image/*"))
                },
                onPickBackdropImage = {
                    pickBackdropLauncher.launch(arrayOf("image/*"))
                },
                onPickLoopVideo = {
                    pickVideoLauncher.launch(arrayOf("video/*"))
                },
            )
        }

        // Collect visualizer config changes to manage video recording
        // This collects from the StateFlow in commonMain and manages the VideoRecorder
        lifecycleScope.launch {
            stateHolder.visualizerConfig.collect { config ->
                if (config.videoRecording.isRecording && videoRecorder == null) {
                    // Initialize and start video recording
                    val outputFile = java.io.File("/sdcard/ChronoVisualizerVideo.mp4")
                    videoRecorder = VideoRecorder.startRecording(
                        visualizerConfig = config,
                        outputFile = outputFile,
                        onFrame = { bitmap ->
                            // Frame captured - VideoRecorder handles encoding internally
                        },
                        onDone = { outputFile ->
                            // Recording finished, video saved to outputFile
                            videoRecorder = null
                            stateHolder.showToast("Video saved to ${outputFile.name}")
                        },
                        onError = { message ->
                            videoRecorder = null
                            stateHolder.showToast("Recording error: $message")
                        },
                    )
                } else if (!config.videoRecording.isRecording && videoRecorder != null) {
                    // Stop recording
                    videoRecorder = null
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        syncPermissions()
        applyThermalAndBatteryGovernor()
    }

    private fun applyThermalAndBatteryGovernor() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        var cap = com.chrono.visualizer.model.VisualizerConfig.MAX_PARTICLES
        if (pm.isPowerSaveMode) {
            cap = minOf(cap, 450)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            when (pm.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_MODERATE -> cap = minOf(cap, 800)
                PowerManager.THERMAL_STATUS_SEVERE,
                PowerManager.THERMAL_STATUS_CRITICAL,
                PowerManager.THERMAL_STATUS_EMERGENCY -> cap = minOf(cap, 300)
                else -> Unit
            }
        }
        stateHolder.updateThermalParticleCap(cap)
    }

    override fun onDestroy() {
        if (isFinishing) {
            stateHolder.release()
        }
        videoRecorder = null
        super.onDestroy()
    }

    private fun loadBitmapFromUri(uri: Uri) = runCatching {
        contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)?.asImageBitmap()
        }
    }.getOrNull()

    private fun audioStoragePermission(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    private fun hasAudioStoragePermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, audioStoragePermission()) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    private fun syncPermissions() {
        stateHolder.onStoragePermissionUpdated(hasAudioStoragePermission())
        stateHolder.onAudioRecordPermissionUpdated(hasRecordAudioPermission())
    }

    private fun requestAllPermissions() {
        val perms = mutableListOf(
            audioStoragePermission(),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms += Manifest.permission.POST_NOTIFICATIONS
        }
        permissionLauncher.launch(perms.toTypedArray())
    }
}