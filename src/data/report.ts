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

export const verified = [
  ["Gradle 8.10.2 · AGP 8.7.3 · Kotlin 2.0.21 · KSP 2.0.21-1.0.28", "Dependencies resolved, version catalog consistent, Java 17 everywhere"],
  ["KSP + Room 2.6.1", "Schema exported (folders, documents, pages, document_fts); every @Query incl. the FTS4 MATCH query validated at compile time"],
  ["Kotlin compile", "0 errors, 0 warnings (deprecated icon APIs were found and replaced)"],
  ["Resources, manifest merge, AAPT2", "Succeeded; launcher icon, splash, FileProvider paths resolve"],
  ["Unit tests", "45 executed, 45 passed, 0 failed — sorting, folders, PBKDF2 (RFC vectors), PDF geometry, quality presets, search queries, backup validation, bitmap sampling, ID-card layout, metadata"],
  ["assembleDebug", "app-debug.apk produced (62,835,078 bytes), min SDK 24, target SDK 35"],
  ["APK inspection (aapt2)", "Only USE_BIOMETRIC and USE_FINGERPRINT requested. No INTERNET, camera or storage permission"],
  ["Android Lint (lintDebug)", "0 errors (remaining warnings are \"newer library version available\" notices)"],
  ["Instrumented test sources", "Room / FTS4 integration tests compile (androidTest)"],
  ["FTS4 semantics on real SQLite", "Room's generated table + sync triggers replayed in SQLite: insert, rename, OCR edit, delete, prefix, CNIC and date phrases, locked-document filtering"],
];

export const notRun = [
  "Instrumented tests (DatabaseInstrumentedTest) — they need an emulator or device, which this sandbox does not have",
  "Running the app on a device: scanner UI, biometric prompt, ML Kit OCR / segmentation and gestures were compiled but not exercised",
  "The GitHub Actions workflow itself (written to spec; the identical Gradle command was run locally)",
  "Release (minified) build",
];

export const found = [
  ["FTS prefix bug", "\"term\"* is NOT a prefix query in FTS4 — the star must be inside the quotes. Found by replaying the schema in SQLite; fixed in SearchQueryBuilder and its tests."],
  ["PIN crash", "Verifying an empty PIN threw IllegalArgumentException (empty HMAC key). Caught by a unit test; verify() now rejects empty input."],
  ["Hidden permissions", "Play-services libraries merged INTERNET and ACCESS_NETWORK_STATE into the manifest. They are removed with tools:node=\"remove\"."],
  ["Blocked event collectors", "Snackbars suspended event collection, delaying navigation after an import by ~4 s. Messages are now launched separately."],
  ["Backup rollback", "Rollback after a cancelled restore would itself be cancelled; it now runs in NonCancellable."],
  ["Vault auto-lock exception", "The 'keep unlocked for share sheet' flag could outlive the share action; it is cleared on resume."],
];
