# Privacy Policy for Chrono

**Effective Date:** 2026-11-29  
**Owner:** [Code-xed](https://github.com/Code-xed)

Chrono ("the App") is a local music player and real-time audio visualizer for Android. This Privacy Policy explains how the App handles information on your device.

## 1. Local Music Library Access & Audio File Permissions
To discover and play music stored on your device, Chrono requests:
- `READ_MEDIA_AUDIO` (Android 13+) or `READ_EXTERNAL_STORAGE` (Android 8.0–12).

The App queries Android's `MediaStore` locally to read track metadata (title, artist, album, duration, and album artwork URI) and play the selected audio files. File metadata and audio files are never uploaded or shared.

## 2. Playback Information
Playback state—such as the currently playing track, queue order, playback position, shuffle/repeat settings, and volume—is managed locally on your device via AndroidX Media3 (`ExoPlayer` and `MediaSessionService`) to support background playback, lock-screen controls, and media notifications.

## 3. Audio Visualization & Real-Time Audio Processing
Chrono requests the `RECORD_AUDIO` permission solely to attach Android's `android.media.audiofx.Visualizer` API to the active Media3 audio session (`audioSessionId`) and read real-time FFT frequency magnitudes.
- The App does **not** record microphone audio, save audio recordings, or transmit audio data off your device.
- All FFT analysis and visual rendering happen strictly in real time in device memory.

## 4. Storage of Application Preferences
In the current implementation, visualizer configuration, parametric EQ settings, and custom presets created during a session are held in memory. Persistent on-device storage of preferences across app restarts is planned; if added in future releases, preferences will remain stored locally on your device *(requires confirmation before publication if cloud backup/sync is ever enabled)*.

## 5. Whether Data Leaves the Device
Based on the current `AndroidManifest.xml` and Gradle configuration:
- The App does **not** declare the `INTERNET` permission.
- The App does **not** transmit personal data, music files, metadata, or audio samples to external servers.

*(Before publishing to Google Play or another store, confirm that no third-party SDK or build-variant plugin introduces network permissions or telemetry.)*

## 6. Third-Party Services and Dependencies
Chrono uses standard local libraries, including:
- Jetpack Compose & Compose Multiplatform
- AndroidX Media3 (`media3-exoplayer`, `media3-session`, `media3-ui`)
- Kotlin Coroutines & Kotlinx Serialization

These libraries run locally on your device and are not configured with external analytics or advertising services.

## 7. Crash Reports and Analytics
Chrono does **not** integrate any third-party crash reporting or analytics SDKs (such as Firebase Crashlytics or Google Analytics). Standard OS-level crash diagnostics may still be handled by Android or your app store if enabled in your device settings *(requires confirmation against your final release distribution channel)*.

## 8. Data Retention and Deletion
Because Chrono does not collect or store personal data on external servers, there is no remote data to retain or delete. Uninstalling the App or clearing its app data from Android Settings removes any locally cached state. You can revoke audio or visualizer permissions at any time in Android Settings.

## 9. Children's Privacy
Chrono does not knowingly collect personal information from children or any other users.

## 10. Policy Updates
This Privacy Policy may be updated from time to time. Any changes will be reflected in this document with an updated effective date.

## 11. Contact Information
If you have questions about this Privacy Policy, please reach out to **Code-xed** via GitHub: https://github.com/Code-xed
