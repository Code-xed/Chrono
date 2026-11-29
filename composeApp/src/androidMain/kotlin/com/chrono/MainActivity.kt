package com.chrono

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.chrono.audio.AndroidVisualizerFftSource
import com.chrono.library.AndroidMediaStoreLibraryRepository
import com.chrono.playback.AndroidMedia3PlaybackController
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val libraryRepo = AndroidMediaStoreLibraryRepository(applicationContext)
        val playbackController = AndroidMedia3PlaybackController(applicationContext)
        val fftSource = AndroidVisualizerFftSource()

        stateHolder = ChronoStateHolder(
            libraryRepository = libraryRepo,
            playbackController = playbackController,
            fftSource = fftSource,
            artworkLoader = { uri -> libraryRepo.loadArtworkBitmap(uri) },
        )

        syncPermissions()
        if (!hasAudioStoragePermission() || !hasRecordAudioPermission()) {
            requestAllPermissions()
        }

        setContent {
            ChronoApp(
                stateHolder = stateHolder,
                onRequestPermissions = { requestAllPermissions() }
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
