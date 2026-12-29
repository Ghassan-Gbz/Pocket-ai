export const modules = [
  { id: "A", title: "Intelligent scanner", body: "Google ML Kit Document Scanner (full mode, gallery import, 30 pages, JPEG + PDF). Pages are copied into private storage at once, 400 px thumbnails are generated, OCR starts automatically. Honest fallback to the Photo Picker when the Play-services module is missing." },
  { id: "B", title: "Offline OCR + search", body: "Bundled ML Kit Latin model — works with no download. Per-page status, paragraphs and line breaks preserved, editable text, retry, TXT export. Room FTS4 index over title, notes and text with a 250 ms debounced live search." },
  { id: "C", title: "Dashboard", body: "Grid/list, five sort orders, default + custom folders with counts, long-press multi-select: move, lock to Vault, merge into a new document, delete with confirmation. Spring-animated quick-action menu." },
  { id: "D", title: "Document viewer", body: "Pager with zoom-aware gestures (pinch, double-tap, no swipe conflicts), rotate, five non-destructive filters, reorder / delete / add pages, rename, notes, share, print." },
  { id: "E", title: "CNIC / ID merger", body: "Two-step front/back flow with an exact A4 preview rendered by the same code as the export. Size and spacing sliders, border guides, JPEG or PDF, saved to IDs & CNIC. Proportions are never distorted." },
  { id: "F", title: "Subject cutout", body: "ML Kit Subject Segmentation with module availability check and on-demand install. Transparent PNG, white, #D6EAF8, #E5E7EB, checkerboard preview. Failure never produces a fake cutout." },
  { id: "G", title: "PDF engine", body: "Android PdfDocument, High / Balanced / Compact presets (92 % · 2400 px, 78 % · 1800 px, 55 % · 1280 px), A4 / Letter / Fit-to-image, sequential low-memory rendering, partial-failure reporting, no watermark." },
  { id: "H", title: "Biometric vault", body: "BiometricPrompt (strong biometrics, device credential on API 30+), optional PBKDF2-HMAC-SHA256 PIN with random salt and lock-out, FLAG_SECURE, auto-lock on background, hidden from lists and search." },
  { id: "I", title: "Settings & backup", body: "Theme, auto OCR, PDF defaults, PIN management, storage usage, ZIP backup / restore through SAF with path-traversal, entry-count and size validation; restored documents always get new IDs." },
];

/**
 * Everything below was produced by the GitHub Actions run that published the APK
 * (job "build" in .github/workflows/build-apk.yml): the command ran, the output exists.
 */
export const verified = [
  ["Kotlin compile + KSP + Room 2.6.1", "assembleDebug succeeded — 0 errors; every @Query, including the FTS4 MATCH query, validated at compile time"],
  ["Resources, manifest merge, AAPT2", "Succeeded; launcher icon, splash theme and FileProvider paths resolve"],
  ["Unit tests (JVM)", "45 run, 0 failures, 0 errors"],
  ["assembleDebug", "PocketScan-AI-debug-1.0.0.apk — 59.9 MB, versionCode 1, versionName 1.0.0"],
  ["assembleRelease (R8, minify + shrink)", "PocketScan-AI-release-1.0.0.apk — 43.4 MB, signed and installable"],
  ["APK inspection (aapt2 dump badging)", "package com.gbz.pocketscan · minSdk 24 · targetSdk 35 · label “PocketScan AI”"],
  ["Permissions in the built APK", "Only USE_BIOMETRIC, USE_FINGERPRINT and the internal DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION. No INTERNET, camera or storage permission"],
  ["Signature (apksigner verify)", "V2 scheme verified — both APKs install on Android 7.0+"],
  ["Publication", "Both APKs, SHA256SUMS.txt and build-report.txt attached to the v1.0.0 release by the workflow"],
];

export const notRun = [
  "Instrumented tests (DatabaseInstrumentedTest) — they need an emulator or device; the CI job runs JVM unit tests only",
  "Running the app on a physical phone: scanner UI, biometric prompt, ML Kit OCR / segmentation and gestures were compiled and packaged, not exercised",
  "Android Lint (lintDebug) is not part of the pipeline",
];

export const found = [
  ["FTS prefix bug", "“term”* is NOT a prefix query in FTS4 — the star must be inside the quotes. Found by replaying the schema in SQLite; fixed in SearchQueryBuilder and its tests."],
  ["PIN crash", "Verifying an empty PIN threw IllegalArgumentException (empty HMAC key). Caught by a unit test; verify() now rejects empty input."],
  ["Hidden permissions", "Play-services libraries merged INTERNET and ACCESS_NETWORK_STATE into the manifest. They are removed with tools:node=\"remove\" — confirmed by aapt2 in the shipped APK."],
  ["Blocked event collectors", "Snackbars suspended event collection, delaying navigation after an import by ~4 s. Messages are now launched separately."],
  ["Backup rollback", "Rollback after a cancelled restore would itself be cancelled; it now runs in NonCancellable."],
  ["Vault auto-lock exception", "The 'keep unlocked for share sheet' flag could outlive the share action; it is cleared on resume."],
  ["Workflow never ran", "The build workflow sat in PocketScanAI/.github/workflows, so GitHub Actions ignored it. It now lives at the repository root and produces the published APKs."],
];
