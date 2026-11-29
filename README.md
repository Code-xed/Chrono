![Chrono Banner](docs/banner.png)

# Chrono: Music Visualizer and Player (`0.1.0-alpha`)

Chrono is a native Android music player and customizable real-time audio visualizer studio built with **Kotlin**, **Compose Multiplatform**, **Material 3**, and **AndroidX Media3**.

## Features

### Implemented
- **Local Music Player (AndroidX Media3)**
  - Scans local device audio via Android `MediaStore` (title, artist, album, duration, album artwork).
  - Searchable music library and interactive playback queue sheet.
  - Play, pause, previous, next, seek bar, volume/mute, shuffle, and repeat modes (`OFF`, `ALL`, `ONE`).
  - Background playback via `MediaSessionService`, audio focus handling, noisy/headphone disconnect handling, and lock-screen/notification media controls.
- **Visualizer Studio (Native Compose `Canvas`)**
  - Real-time FFT audio capture via `android.media.audiofx.Visualizer` bound to Media3's `audioSessionId`.
  - **14 Built-in Studio Presets** (including *Remix Nation Prism*, *NCS Classic Gold*, *Trap Nation Hyper-Stack*, *Drift Phonk Razor*, *Monstercat Precision*, *MilkDrop Psychedelic 12x*, and more).
  - **7 Spectrum Render Modes**: Stacked, Ribbon, Single Line, Dual Line, Bars, Hybrid, and Bidirectional.
  - **5-Band Parametric EQ & Live FFT Graph**: Interactive frequency/gain/Q controls with spatial routing (`4-Corner`, `Vertical`, `Log Wrap`, `Directional`), noise gate, peak focus, symmetry, and arc windowing.
  - **Atomic Particle Studio**: Up to 1,500 particles, 5 emitter modes (`Z-Warp`, `Radial`, `Peaks`, `Vortex`, `Embers`), 6 shapes (`Bokeh`, `Star`, `Diamond`, `Hexagon`, `Streak`, `Ring`), bass surge, and beat flash.
  - **Impact & Backdrop FX**: Bass shockwaves, chromatic RGB pulse, camera shake, center emblem with album artwork, procedural backdrops, and Zen Mode.

### Planned
- Persistent on-device storage for custom presets and user preferences across app restarts.
- Custom backdrop image picker UI in the Scene tab.
- Additional Compose Multiplatform targets beyond Android in future releases.

## Technology Stack
- **Language:** Kotlin 2.1.0
- **UI:** Compose Multiplatform 1.7.3, Material 3
- **Playback:** AndroidX Media3 1.5.1 (`media3-exoplayer`, `media3-session`, `media3-ui`)
- **Async & Serialization:** Kotlinx Coroutines 1.9.0, Kotlinx Serialization 1.7.3
- **Audio Analysis:** Android `android.media.audiofx.Visualizer`
- **Build System:** Gradle 8.11.1 (Kotlin DSL)

## Supported Android Version
- **Minimum SDK:** Android 8.0 (API 26)
- **Target / Compile SDK:** Android 15 (API 35)

## Installation (Alpha 0.1.0)
1. Download the latest APK from the [GitHub Releases](https://github.com/Code-xed/chrono/releases) prerelease page (or from the **GitHub Actions** workflow artifacts).
2. Install the APK on an Android 8.0+ device.
3. Grant **Music & Audio** (`READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE`), **Microphone/Visualizer** (`RECORD_AUDIO` for `Visualizer` FFT capture), and **Notifications** (`POST_NOTIFICATIONS`) permissions when prompted.

## Build Information
All Android builds are verified through **GitHub Actions** ([`.github/workflows/android-build.yml`](.github/workflows/android-build.yml)) using JDK 17 and Gradle 8.11.1 (`gradle :composeApp:assembleDebug --no-daemon`).

> *Note: Local Gradle builds are not run in this development environment; CI is the source of truth for build verification.*

## License
Chrono is **proprietary software** (free for personal use, **not** open source). See [LICENSE](LICENSE) for full terms.

## Privacy Policy
See [PRIVACY.md](PRIVACY.md) for details on permissions and local data handling.

## Support the Developer
If you enjoy using Chrono, consider supporting its development:

[![Buy Me A Coffee](https://img.shields.io/badge/Buy%20Me%20A%20Coffee-FFDD00?style=for-the-badge&logo=buy-me-a-coffee&logoColor=black)](https://buymeacoffee.com/YOUR_USERNAME)
