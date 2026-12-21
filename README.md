<div align="center">

<br />

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png" width="112" height="112" alt="VDM Logo" />

<h1>V D M</h1>

<p><strong>A Pure AMOLED, Zero-Compromise Android Download Manager</strong></p>

<p>
  <code>#000000</code> Pure Black &nbsp;·&nbsp; <code>#FFFFFF</code> Crisp White &nbsp;·&nbsp; 100% Offline &amp; Local &nbsp;·&nbsp; Full ADM Power
</p>

<br />

<p>
  <a href="https://github.com/actions">
    <img src="https://img.shields.io/badge/APK_BUILD-GITHUB_ACTIONS-000000?style=for-the-badge&logo=githubactions&logoColor=white&labelColor=161616" alt="GitHub Actions" />
  </a>
  <img src="https://img.shields.io/badge/ANDROID-API_24--36-000000?style=for-the-badge&logo=android&logoColor=white&labelColor=161616" alt="Android API 24-36" />
  <img src="https://img.shields.io/badge/KOTLIN-2.4.21-000000?style=for-the-badge&logo=kotlin&logoColor=white&labelColor=161616" alt="Kotlin" />
  <img src="https://img.shields.io/badge/JETPACK_COMPOSE-MATERIAL_3-000000?style=for-the-badge&logo=jetpackcompose&logoColor=white&labelColor=161616" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/THEME-PURE_AMOLED-FFFFFF?style=for-the-badge&logoColor=000000&labelColor=000000" alt="Pure AMOLED" />
  <img src="https://img.shields.io/badge/PRIVACY-100%25_OFFLINE-000000?style=for-the-badge&logo=shield&logoColor=white&labelColor=161616" alt="100% Offline" />
</p>

<br />

<p>
  <a href="#-highlights"><strong>Highlights</strong></a> &nbsp;•&nbsp;
  <a href="#-amoled-design-system"><strong>Design</strong></a> &nbsp;•&nbsp;
  <a href="#-architecture"><strong>Architecture</strong></a> &nbsp;•&nbsp;
  <a href="#-get-the-apk"><strong>Get APK</strong></a> &nbsp;•&nbsp;
  <a href="#-local-development"><strong>Build Locally</strong></a> &nbsp;•&nbsp;
  <a href="#-permissions"><strong>Permissions</strong></a>
</p>

<br />

<img src="https://img.shields.io/badge/%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC-000000?style=flat-square" alt="divider" />

</div>

<br />

## ✦ Overview

**VDM** is a modern, monochrome Android download manager built with **Kotlin & Jetpack Compose** that brings the complete power-user feature set of classic **ADM** into an ultra-minimal **Pure AMOLED** interface.

No accounts. No cloud sync. No bloat. No chromatic noise. Just razor-sharp typography, live tabular telemetry, multi-threaded speed, and total local ownership of your files.

<br />

## ⚡ Highlights

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>🚀 Multi-Threaded Engine & Turbo Mode</h3>
      <p>High-speed concurrent segmented transfers powered by <strong>OkHttp</strong> with live speed/ETA telemetry, pause &amp; resume, retry controls, and a dedicated foreground data-sync service.</p>
    </td>
    <td width="50%" valign="top">
      <h3>🎯 Direct Open + File Inspector</h3>
      <p>Tap any completed file to launch it directly in its native app — <strong>Package Installer</strong> for APKs, your preferred <strong>video/audio player</strong>, gallery, or PDF reader. A dedicated <strong><code>(i)</code></strong> button opens deep per-file details.</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>📋 Smart Multi-Link Clipboard & Batch</h3>
      <p>Copy multiple URLs at once and VDM detects them as separate links to queue one by one. Supports ADM-style wildcard numeric ranges like <code>episode_[01-12].mkv</code>.</p>
    </td>
    <td width="50%" valign="top">
      <h3>🌐 Built-In Browser & Sniffer</h3>
      <p>Integrated browser with multi-tab management, bookmarks, reload/navigation controls, and automatic detection of downloadable direct links and <strong>HLS (<code>.m3u8</code>)</strong> media streams.</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>🧲 Torrent & Magnet Support</h3>
      <p>Handles <code>magnet:?</code> links via system intent interception and parses <code>.torrent</code> metadata locally without leaving the app.</p>
    </td>
    <td width="50%" valign="top">
      <h3>⏰ Scheduler & Boot Resume</h3>
      <p>Automate download windows by day and time, configure real-time speed limits, and automatically recover scheduled transfers after device reboot.</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>🗂 Smart Sort & All Files Control</h3>
      <p>Auto-organizes files into category folders under <code>/Download/VDM/&lt;Category&gt;</code> (with SAF custom folder fallback) and supports permanent in-app deletion with <strong>All Files Access</strong>.</p>
    </td>
    <td width="50%" valign="top">
      <h3>🔒 Integrity & 100% Offline Privacy</h3>
      <p>Computes <strong>MD5</strong> &amp; <strong>SHA-256</strong> file hashes inside the Inspector, includes local backup/restore, and stores everything on-device with <strong>Room</strong> &amp; <strong>DataStore</strong>.</p>
    </td>
  </tr>
</table>

<br />

## 🖤 AMOLED Design System

Designed strictly around **true-off OLED black** and **high-contrast neutral grays** — zero chromatic accents anywhere in the UI.

<div align="center">

| Token | Swatch | Hex | Role |
| :--- | :---: | :---: | :--- |
| `AmoledBlack` | ![#000000](https://img.shields.io/badge/%20-000000?style=flat-square) | `#000000` | Root canvas & true-off OLED background |
| `SurfaceLow` | ![#080808](https://img.shields.io/badge/%20-080808?style=flat-square) | `#080808` | Subtle button & icon containers |
| `SurfaceBase` | ![#0E0E0E](https://img.shields.io/badge/%20-0E0E0E?style=flat-square) | `#0E0E0E` | Dialogs, sheets & elevated surfaces |
| `SurfaceHigh` | ![#161616](https://img.shields.io/badge/%20-161616?style=flat-square) | `#161616` | Selected rows & interactive highlight |
| `HairlineBorder` | ![#222222](https://img.shields.io/badge/%20-222222?style=flat-square) | `#222222` | Crisp 1dp structural dividers |
| `InkSecondary` | ![#A0A0A0](https://img.shields.io/badge/%20-A0A0A0?style=flat-square) | `#A0A0A0` | Secondary labels & metadata |
| `PureWhite` | ![#FFFFFF](https://img.shields.io/badge/%20-FFFFFF?style=flat-square) | `#FFFFFF` | Primary text, active tracks & primary actions |

</div>

<br />

### Typography (Locally Bundled)

| Role | Font Family | Usage |
| :--- | :--- | :--- |
| **Display & Headings** | `Space Grotesk` | Titles, buttons, navigation headers |
| **UI & Body** | `Inter` | File names, descriptions, controls |
| **Metrics & Telemetry** | `JetBrains Mono` | Speed, size, ETA & percentages (`tnum` tabular numerals) |

<br />

## 🧱 Architecture

Clean, offline-first **MVVM** architecture built with **Kotlin Coroutines**, **StateFlow**, **Room**, and **Jetpack Compose**:

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # Edge-to-edge host, SEND & magnet: intent handling
├── VdmApplication.kt                # App container initialization
├── data/
│   ├── VdmRepository.kt             # Unified local repository
│   └── local/
│       ├── DownloadModels.kt        # Room entities, enums & smart-sort rules
│       ├── VdmDao.kt                # Reactive Flow queries & batch mutations
│       ├── VdmDatabase.kt           # Local SQLite database (Room 2.7.0)
│       └── SettingsStore.kt         # Preferences persistence (DataStore 1.1.7)
├── engine/
│   ├── DownloadEngine.kt            # Segmented OkHttp engine, speed limiter & telemetry
│   ├── DownloadForegroundService.kt # Persistent notification & background execution
│   └── StorageExporter.kt           # All Files Access, MediaStore, SAF, direct open & APK install
├── ui/
│   ├── VdmAppRoot.kt                # Adaptive navigation shell & routing
│   ├── VdmViewModel.kt              # Unified state, clipboard detection & queue actions
│   ├── components/VdmComponents.kt  # Monochrome bars, pills & empty-state artwork
│   ├── screens/
│   │   ├── DownloadsScreen.kt       # Minimal main queue, batch actions & direct open
│   │   ├── AddDownloadSheets.kt     # Link, batch wildcard & torrent/magnet sheets
│   │   ├── FileInspectorScreen.kt   # Deep file telemetry, hashes, open, share & delete
│   │   ├── BrowserScreen.kt         # Multi-tab WebView browser & media sniffer
│   │   ├── SchedulerScreen.kt       # Time windows & repeat day schedules
│   │   └── SettingsScreen.kt        # Engine, storage, sorting, limits & backup/restore
│   └── theme/                       # Pure AMOLED Color, Type & Theme definitions
└── util/
    ├── FormatUtils.kt               # MIME resolution, URL extractor, wildcard expander & hashing
    ├── TorrentParser.kt             # Local magnet & torrent parsing
    └── BackupManager.kt             # Local JSON backup/restore utilities
```

<br />

## 🛠 Tech Stack

| Layer | Library / Version |
| :--- | :--- |
| **Language** | Kotlin `2.4.21` |
| **Build System** | Android Gradle Plugin `9.1.1` · KSP `2.3.14` |
| **UI Framework** | Jetpack Compose BOM `2024.09.00` · Material 3 · Navigation Compose `2.8.9` |
| **Networking** | OkHttp `4.10.0` · Logging Interceptor `4.10.0` |
| **Persistence** | Room `2.7.0` · DataStore Preferences `1.1.7` · DocumentFile `1.0.1` |
| **Serialization** | Moshi `1.15.2` (KSP Codegen) |
| **Concurrency** | Kotlinx Coroutines `1.10.2` · Lifecycle Compose `2.8.7` |
| **Testing** | JUnit `4.13.2` · Robolectric `4.16.1` · Compose UI Test |

<br />

## 📦 Get the APK

This repository ships with a preconfigured **GitHub Actions** pipeline (`.github/workflows/android-build.yml`) that runs unit/Robolectric tests and builds installable **Debug** and **Release** APKs automatically.

1. Push this repository to GitHub (or use the AI Studio GitHub export button).
2. Open the **Actions** tab → **Build VDM Android APK** (runs automatically on every push to `main`/`master`, or trigger manually via **Run workflow**).
3. Download the **`VDM-APKs`** artifact containing:
   - `VDM-debug.apk`
   - `VDM-release.apk`
4. Push a version tag like `v1.0.0` to automatically publish a **GitHub Release** with both APKs attached.

<details>
<summary><strong>🔑 Optional: Sign Release APKs with your own Upload Keystore</strong></summary>
<br />

Out of the box, CI generates a signing key automatically so every build succeeds immediately. To sign Release APKs with your own permanent upload keystore (alias `upload`), add these **Repository Secrets** under **Settings → Secrets and variables → Actions**:

| Secret | Description |
| :--- | :--- |
| `KEYSTORE_BASE64` | Base64-encoded `.jks` file (`base64 -w 0 my-upload-key.jks`) |
| `STORE_PASSWORD` | Keystore password |
| `KEY_PASSWORD` | Key password |

</details>

<br />

## 💻 Local Development

### Prerequisites
- **JDK 21**
- **Android SDK** (API 36, Min SDK 24)

### Common Commands

```bash
# Run unit & Robolectric tests
./gradlew :app:testDebugUnitTest

# Build Debug APK
./gradlew :app:assembleDebug

# Build Release APK (requires keystore env vars)
./gradlew :app:assembleRelease
```

<br />

## 🔐 Permissions

| Permission | Purpose |
| :--- | :--- |
| `INTERNET` / `ACCESS_NETWORK_STATE` | Download transfers and network state checks |
| `FOREGROUND_SERVICE` / `DATA_SYNC` / `WAKE_LOCK` | Keep active downloads running reliably in the background |
| `POST_NOTIFICATIONS` | Live speed, progress, and completion alerts |
| `RECEIVE_BOOT_COMPLETED` | Restore scheduled downloads after device restart |
| `MANAGE_EXTERNAL_STORAGE` | Save directly to `/Download/VDM/` and permanently delete files inside VDM |
| `REQUEST_INSTALL_PACKAGES` | Launch the system Package Installer directly for downloaded `.apk` files |
| `READ/WRITE_EXTERNAL_STORAGE` | Legacy storage compatibility on Android 12 and below |

<br />

<div align="center">

<img src="https://img.shields.io/badge/%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC%E2%96%AC-000000?style=flat-square" alt="divider" />

<br /><br />

<p><strong>VDM</strong> — Pure Black. Pure Speed. Zero Noise.</p>

<p>
  <a href="#v-d-m"><strong>↑ Back to top</strong></a>
</p>

</div>
