package com.chrono

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import com.chrono.audio.AndroidVisualizerFftSource
import com.chrono.library.AndroidMediaStoreLibraryRepository
import com.chrono.playback.AndroidMedia3PlaybackController
import com.chrono.shared.AndroidPreferencesStore
import com.chrono.shared.ChronoStateHolder

class MainActivity : ComponentActivity() {

    private lateinit var stateHolder: ChronoStateHolder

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val libraryRepo = AndroidMediaStoreLibraryRepository(applicationContext)
        val playbackController = AndroidMedia3PlaybackController(applicationContext)
        val fftSource = AndroidVisualizerFftSource()
        val preferencesStore = AndroidPreferencesStore(applicationContext)

        stateHolder = ChronoStateHolder(
            libraryRepository = libraryRepo,
            playbackController = playbackController,
            fftSource = fftSource,
            preferencesStore = preferencesStore,
            artworkLoader = { uri -> libraryRepo.loadArtworkBitmap(uri) },
        )

        syncPermissions()
        if (!hasAudioStoragePermission() || !hasRecordAudioPermission()) {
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
            )
        }
    }

    override fun onResume() {
        super.onResume()
        syncPermissions()
    }

    override fun onDestroy() {
        if (isFinishing) {
            stateHolder.release()
        }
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
            Manifest.permission.RECORD_AUDIO,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms += Manifest.permission.POST_NOTIFICATIONS
        }
        permissionLauncher.launch(perms.toTypedArray())
    }
}
