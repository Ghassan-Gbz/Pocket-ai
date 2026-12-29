# PocketScan AI 1.0.0 — download & install

## Download links (signed, built by CI from this repository)

| Build | Size | Direct link |
| --- | --- | --- |
| **Release** (recommended, R8-minified) | 43.4 MB | https://github.com/Ghassan-Gbz/Pocket-ai/releases/latest/download/PocketScan-AI-release-1.0.0.apk |
| **Debug** (identical features, larger) | 59.9 MB | https://github.com/Ghassan-Gbz/Pocket-ai/releases/latest/download/PocketScan-AI-debug-1.0.0.apk |
| Release page (notes, sizes, checksums) | — | https://github.com/Ghassan-Gbz/Pocket-ai/releases/latest |
| SHA-256 checksums | — | https://github.com/Ghassan-Gbz/Pocket-ai/releases/latest/download/SHA256SUMS.txt |
| Machine-readable build report | — | https://github.com/Ghassan-Gbz/Pocket-ai/releases/latest/download/build-report.txt |

The `latest` links always resolve to the newest published build, so they stay valid after every rebuild.

## Verify (optional)

```bash
sha256sum PocketScan-AI-release-1.0.0.apk
# compare with SHA256SUMS.txt from the release
```

## Install on the phone

1. Open the release link on the phone (or copy the APK to it).
2. Open the file from **Downloads** / **Files**; allow *Install unknown apps* for the browser or file
   manager once.
3. Tap **Install → Open**. Android 7.0 (API 24) or newer.
4. First scan may ask Google Play services to download the document-scanner module (needs internet once).
   Offline OCR, PDF export, the ID-card merger, filters and the vault work immediately.

USB alternative: `adb install PocketScan-AI-release-1.0.0.apk`

## What the APK contains

Package `com.gbz.pocketscan` · versionName 1.0.0 · minSdk 24 · targetSdk 35 · permissions requested:
`USE_BIOMETRIC`, `USE_FINGERPRINT` (no internet, camera or storage permission).

| Module | Status in this build |
| --- | --- |
| ML Kit Document Scanner (full mode, gallery import, 30 pages) | included, needs the Play-services module on first use |
| Offline OCR (bundled Latin model) + FTS4 full-text search | included, works with no network |
| Dashboard: grid/list, 5 sort orders, folders, multi-select move/merge/lock/delete | included |
| Viewer: zoom pager, rotate, 5 filters, page reorder/delete/add, notes, rename | included |
| PDF studio: High/Balanced/Compact presets, A4/Letter/Fit, share/save/print | included |
| CNIC / ID-card front-back merger with exact A4 preview | included |
| Subject cutout (transparent PNG, 4 backgrounds) | included, needs the Play-services module on first use |
| Biometric vault + PBKDF2 PIN, FLAG_SECURE, auto-lock | included |
| Settings and ZIP backup / restore (SAF) | included |

## Rebuild it

GitHub Actions → **Build PocketScan AI APK** → *Run workflow* (also runs on every push).
The job compiles debug + release with JDK 17, runs the 45 JVM unit tests, inspects the APK with
`aapt2` / `apksigner`, then publishes the assets above.

Workflow: `.github/workflows/build-apk.yml` · Android project: `PocketScanAI/` · Portal: `src/`
