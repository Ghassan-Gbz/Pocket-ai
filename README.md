# Pocket-ai — PocketScan AI

Premium native Android document scanner (Kotlin · Jetpack Compose · Material 3 · ML Kit · Room) plus the
web portal that documents, verifies and hands out the build.

**Download the APK**

| Build | Link |
| --- | --- |
| Release (recommended, R8-minified) | <https://github.com/Ghassan-Gbz/Pocket-ai/releases/latest/download/PocketScan-AI-release-1.0.0.apk> |
| Debug (same features, larger) | <https://github.com/Ghassan-Gbz/Pocket-ai/releases/latest/download/PocketScan-AI-debug-1.0.0.apk> |
| All releases, notes and SHA-256 | <https://github.com/Ghassan-Gbz/Pocket-ai/releases> |

Requires Android 7.0 (API 24) or newer. Allow *Install unknown apps* for the app you open the file with,
then install. The APK asks for biometric permission only — no internet, camera or storage permission.

## Repository layout

```
.                                    Vite + React + Tailwind project portal (npm run dev)
├── src/                             the portal: feature report, source browser, download section
├── PocketScanAI/                    the complete Android app (Gradle 8.10.2 · AGP 8.7.3 · Kotlin 2.0.21)
│   └── app/src/main/java/com/gbz/pocketscan/
│       ├── data/                    Room (entities, DAO, FTS4), repositories, backup
│       ├── domain/                  ML Kit OCR + subject cutout, PDF/ID-card export, filters, vault auth
│       └── ui/                      Compose theme, components, navigation, 8 screens
└── .github/workflows/build-apk.yml  CI: compiles, tests, inspects, signs and publishes the APKs
```

## Build the APK

CI (no tools needed): push to any branch → **Actions → Build PocketScan AI APK**. The job compiles the
debug and release variants with JDK 17, runs the JVM unit tests, inspects the APK with `aapt2`/`apksigner`,
then attaches the APKs, `SHA256SUMS.txt` and `build-report.txt` to the `v1.0.0` release.

Locally:

```bash
cd PocketScanAI
echo "sdk.dir=/path/to/Android/sdk" > local.properties   # or set ANDROID_HOME
gradle wrapper --gradle-version 8.10.2                   # once, if you want ./gradlew
gradle testDebugUnitTest
gradle assembleDebug      # → app/build/outputs/apk/debug/app-debug.apk
gradle assembleRelease    # → app/build/outputs/apk/release/app-release.apk
```

Release signing: set `POCKETSCAN_KEYSTORE`, `POCKETSCAN_STORE_PASSWORD`, `POCKETSCAN_KEY_ALIAS` and
`POCKETSCAN_KEY_PASSWORD` to sign with your own key; without them the release variant is signed with the
debug key so that it stays installable for sideloading.

## Portal (this repository root)

```bash
npm install
npm run dev      # http://localhost:5173
npm run build    # single-file production build in dist/
```

The portal embeds every Android source file at build time, so the browser view and the “download source”
ZIP always match the code in the repository.

Built by Ghassan Bin Zia.
