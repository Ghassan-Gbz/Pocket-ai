# PocketScan AI

Premium native Android document scanner — scanner, offline OCR, PDF studio, ID-card merger, subject cutout and a biometric vault.
**Built by Ghassan Bin Zia** · `com.gbz.pocketscan` · v1.0.0 · 100% offline · zero ads · zero watermarks · no tracking.

Kotlin 2.0.21 · Jetpack Compose + Material 3 · Clean MVVM + Repository · Room (+FTS4) · DataStore · ML Kit · AndroidX Biometric.

## Features

| Module | What it does |
| --- | --- |
| Scanner | Google ML Kit Document Scanner (full mode, gallery import, 30 pages). Pages are copied to private storage immediately and thumbnails (400 px) are generated. Fallback: Photo Picker multi-import when the scanner module is unavailable. |
| OCR | Bundled ML Kit Latin text recognition (works offline). Per-page status, paragraphs and line breaks preserved, editable text, copy/share/TXT export, retry. Indexed in an FTS4 table. |
| Dashboard | Grid/list, 5 sort orders, default + custom folders, live search (250 ms debounce), long-press multi-select (move, lock to vault, merge, delete). |
| Viewer | Pager with pinch / double-tap zoom that does not fight the pager, rotate, 5 non-destructive filters (Original, Crisp B&W, Magic Color, High Contrast, Grayscale), reorder/delete/add pages, rename, notes, PDF export. |
| PDF engine | `android.graphics.pdf.PdfDocument`; High 92 %/2400 px, Balanced 78 %/1800 px, Compact 55 %/1280 px; A4 / Letter / Fit-to-image; share, save to Downloads, print; partial failures are reported. |
| ID card merger | Two-step front/back flow, exact A4 preview, spacing & size controls, border guides, JPEG/PDF, saved to *IDs & CNIC*. |
| Subject cutout | ML Kit Subject Segmentation (Play services module, checked/downloaded on demand), transparent / white / #D6EAF8 / #E5E7EB backgrounds, checkerboard preview, save PNG, share. |
| Vault | BiometricPrompt (strong biometrics, + device credential on API 30+), optional PBKDF2-HMAC-SHA256 PIN with random salt, FLAG_SECURE, auto-lock when the app is backgrounded, vault docs hidden from lists and search. |
| Settings & backup | Theme, auto OCR, PDF defaults, PIN management, storage usage, ZIP backup/restore through SAF (path-traversal and size validated, new IDs on restore). |

## Honest platform notes

* **Document scanner & subject segmentation** are delivered by Google Play services. On first use the module may need to download (internet once). The app checks availability, shows progress/errors and falls back to the gallery import; it never fakes a cutout.
* **OCR is bundled** (`com.google.mlkit:text-recognition`) and works immediately, offline.
* **No INTERNET permission is declared.** Module downloads are performed by Google Play services itself.
* **No native perspective-crop fallback** is included: when the scanner is unavailable the fallback is import-from-gallery only.
* `PdfDocument` embeds bitmaps losslessly. File size is controlled by the preset's maximum dimension and by a JPEG re-compression pass at the preset quality before drawing; it is not an embedded-JPEG stream.
* On Android 7–9 "Save" uses the system *Create document* dialog (MediaStore writes need a storage permission there, which this app intentionally never requests).
* Biometric + device credential together are only supported by Android on API 30+; below that biometrics only (PIN is the fallback).

## Build

Requirements: JDK 17, Android SDK platform 35 + build-tools (Android Studio Ladybug or newer, or the command-line SDK), Gradle 8.10.2.

```bash
# one-time: generate a standard Gradle wrapper (no binary wrapper jar is committed)
gradle wrapper --gradle-version 8.10.2

./gradlew assembleDebug          # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # JVM unit tests
./gradlew connectedDebugAndroidTest   # Room/FTS4 integration tests (device or emulator)
```

Create `local.properties` with `sdk.dir=/path/to/Android/sdk` if `ANDROID_HOME` is not set.

### Version compatibility

AGP 8.7.3 · Gradle 8.10.2 · Kotlin 2.0.21 (+ `org.jetbrains.kotlin.plugin.compose`) · KSP 2.0.21-1.0.28 · Compose BOM 2024.10.01 · Room 2.6.1 · Navigation 2.8.4 · Lifecycle 2.8.7 · Java 17 everywhere.

## Get the APK

Ready-built, signed APKs — produced by the workflow in `.github/workflows/build-apk.yml` (repository root, required
for GitHub Actions to pick it up):

* Release build: <https://github.com/Ghassan-Gbz/Pocket-ai/releases/latest/download/PocketScan-AI-release-1.0.0.apk>
* Debug build: <https://github.com/Ghassan-Gbz/Pocket-ai/releases/latest/download/PocketScan-AI-debug-1.0.0.apk>
* Checksums and build report: <https://github.com/Ghassan-Gbz/Pocket-ai/releases>

To rebuild: **Actions → Build PocketScan AI APK → Run workflow** (it also runs on every push). The job runs
`assembleDebug`, `testDebugUnitTest` and `assembleRelease`, inspects the APK with `aapt2` and `apksigner`, then
uploads the artifact **PocketScan-AI-apk** and updates the release assets.

On the phone allow *Install unknown apps* for your browser/file manager, open the APK and install (Android 7.0+).
The release variant is signed with your keystore when `POCKETSCAN_KEYSTORE`, `POCKETSCAN_STORE_PASSWORD`,
`POCKETSCAN_KEY_ALIAS` and `POCKETSCAN_KEY_PASSWORD` are provided, otherwise with the debug key so it stays
installable.

## Architecture

```
data/local        Room: entities, DAO (transactions, FTS4 MATCH), AppDatabase (explicit migrations, no destructive fallback)
data/repository   DocumentRepository, StorageManager, PreferencesRepository (DataStore), BackupManager
domain/ml         OcrProcessor, SubjectCutoutProcessor
domain/export     PdfExporter, IdCardMerger, ImageFilters, ShareHelper
domain/security   VaultAuthManager (PBKDF2 PIN + BiometricPrompt), VaultSession
ui/               theme, components, navigation, screens (Home, Viewer, OCR, ID card, Cutout, Vault, Settings, Tools)
```

Private files live in `filesDir/documents/{documentId}/`; temporary exports in `cacheDir/exports/` (the only path exposed through FileProvider).
