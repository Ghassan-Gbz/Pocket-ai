import { useState } from "react";
import PhoneMock from "./components/PhoneMock";
import SourceBrowser from "./components/SourceBrowser";
import { found, modules, notRun, verified } from "./data/report";
import { buildZip } from "./lib/zip";
import { kotlinFiles, sourceFiles, totalLines } from "./lib/sources";

const tree = `PocketScanAI/
├── settings.gradle.kts · build.gradle.kts · gradle.properties
├── gradle/libs.versions.toml
├── .github/workflows/build-apk.yml
├── README.md
└── app/
    ├── build.gradle.kts · proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── res/ (drawable, mipmap-anydpi-v26, values, xml/file_paths · backup_rules · data_extraction_rules)
        │   └── java/com/gbz/pocketscan/
        │       ├── PocketScanApp.kt · MainActivity.kt · AppProviders.kt
        │       ├── data/local/        Entities · DocumentDao · AppDatabase
        │       ├── data/repository/   DocumentRepository · StorageManager · PreferencesRepository
        │       │                      BackupManager · DocumentSorter (sort, search query, folder rules)
        │       ├── domain/ml/         OcrProcessor · SubjectCutoutProcessor
        │       ├── domain/export/     PdfExporter · PdfModels · IdCardMerger · ImageFilters · ShareHelper
        │       ├── domain/security/   VaultAuthManager (PBKDF2 PIN + biometrics) · VaultSession
        │       └── ui/                theme · components · navigation · screens/
        │                              home · viewer · ocr · idcard · cutout · vault · settings · tools
        ├── test/         8 JVM test classes (45 tests)
        └── androidTest/  Room + FTS4 integration tests`;

function Section({ id, eyebrow, title, children }: { id: string; eyebrow: string; title: string; children: React.ReactNode }) {
  return (
    <section id={id} className="mx-auto max-w-6xl scroll-mt-20 px-5 py-14">
      <div className="mb-2 text-xs font-semibold uppercase tracking-[0.18em] text-teal-400">{eyebrow}</div>
      <h2 className="mb-7 text-3xl font-bold tracking-tight text-[#F3F6FA] sm:text-4xl">{title}</h2>
      {children}
    </section>
  );
}

function Check() {
  return (
    <span className="mt-0.5 flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-teal-500/20 text-teal-300">
      <svg viewBox="0 0 20 20" className="h-3 w-3" fill="none" stroke="currentColor" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round"><path d="m4 10 4 4 8-8" /></svg>
    </span>
  );
}

export default function App() {
  const [downloading, setDownloading] = useState(false);

  const download = () => {
    setDownloading(true);
    try {
      const blob = buildZip(sourceFiles, "PocketScanAI");
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = "PocketScanAI-source.zip";
      a.click();
      setTimeout(() => URL.revokeObjectURL(url), 2000);
    } finally {
      setDownloading(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#0B0F14] text-[#F3F6FA] antialiased" style={{ fontFamily: "Inter, ui-sans-serif, system-ui, -apple-system, 'Segoe UI', sans-serif" }}>
      <header className="sticky top-0 z-30 border-b border-[#232D3B] bg-[#0B0F14]/85 backdrop-blur">
        <div className="mx-auto flex max-w-6xl items-center justify-between px-5 py-3">
          <a href="#top" className="flex items-center gap-2.5">
            <span className="flex h-8 w-8 items-center justify-center rounded-[10px] bg-[#14B8A6]">
              <svg viewBox="0 0 24 24" className="h-4 w-4" fill="none" stroke="#042F2B" strokeWidth="2.4" strokeLinecap="round"><path d="M4 9V6a2 2 0 0 1 2-2h3M15 4h3a2 2 0 0 1 2 2v3M20 15v3a2 2 0 0 1-2 2h-3M9 20H6a2 2 0 0 1-2-2v-3M7 12h10" /></svg>
            </span>
            <span className="font-semibold">PocketScan AI</span>
          </a>
          <nav className="hidden gap-6 text-sm text-[#8FA0B5] sm:flex">
            <a className="hover:text-white" href="#features">Features</a>
            <a className="hover:text-white" href="#verification">Verification</a>
            <a className="hover:text-white" href="#source">Source</a>
            <a className="hover:text-white" href="#install">Get the APK</a>
          </nav>
        </div>
      </header>

      <main id="top">
        <div className="relative overflow-hidden">
          <div className="pointer-events-none absolute -top-40 left-1/2 h-[480px] w-[900px] -translate-x-1/2 rounded-full bg-teal-500/10 blur-3xl" />
          <div className="relative mx-auto grid max-w-6xl items-center gap-12 px-5 pb-16 pt-14 lg:grid-cols-[1.15fr_0.85fr]">
            <div>
              <div className="mb-5 inline-flex items-center gap-2 rounded-full border border-[#232D3B] bg-[#141B24] px-3 py-1 text-xs text-[#8FA0B5]">
                <span className="h-1.5 w-1.5 rounded-full bg-teal-400" /> Native Android · Kotlin · Jetpack Compose · v1.0.0
              </div>
              <h1 className="text-4xl font-extrabold leading-[1.05] tracking-tight sm:text-6xl">
                Scan. Read. Protect.<br />
                <span className="bg-gradient-to-r from-teal-300 to-cyan-300 bg-clip-text text-transparent">All on your phone.</span>
              </h1>
              <p className="mt-6 max-w-xl text-lg leading-relaxed text-[#8FA0B5]">
                PocketScan AI is a complete, offline document scanner for Android: smart scanning, on-device OCR with full-text search, a PDF studio, a CNIC merger, background removal and a biometric vault.
                This page is the project portal — the full source code, the verified build report and install instructions.
              </p>
              <div className="mt-8 flex flex-wrap gap-3">
                <a href="#source" className="rounded-xl bg-[#14B8A6] px-5 py-3 text-sm font-semibold text-[#042F2B] transition hover:bg-teal-300">Browse the source</a>
                <button onClick={download} disabled={downloading} className="rounded-xl border border-[#2a3646] bg-[#141B24] px-5 py-3 text-sm font-semibold text-white transition hover:border-teal-500">
                  Download source (.zip)
                </button>
                <a href="#install" className="rounded-xl px-5 py-3 text-sm font-semibold text-teal-300 hover:text-teal-200">How to get the APK →</a>
              </div>
              <dl className="mt-10 grid max-w-xl grid-cols-2 gap-4 sm:grid-cols-4">
                {[
                  [String(sourceFiles.length), "project files"],
                  [totalLines.toLocaleString(), "lines of code"],
                  ["45/45", "unit tests passed"],
                  ["0", "ads · trackers · watermarks"],
                ].map(([v, l]) => (
                  <div key={l} className="rounded-2xl border border-[#232D3B] bg-[#141B24] px-4 py-3">
                    <dt className="text-2xl font-bold text-white">{v}</dt>
                    <dd className="text-xs text-[#8FA0B5]">{l}</dd>
                  </div>
                ))}
              </dl>
            </div>
            <PhoneMock />
          </div>
        </div>

        <Section id="features" eyebrow="What's inside" title="Nine modules, every button wired to real code">
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {modules.map((m) => (
              <article key={m.id} className="rounded-2xl border border-[#232D3B] bg-[#141B24] p-5 transition hover:border-teal-500/50">
                <div className="mb-3 flex items-center gap-3">
                  <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-teal-500/15 text-sm font-bold text-teal-300">{m.id}</span>
                  <h3 className="font-semibold">{m.title}</h3>
                </div>
                <p className="text-sm leading-relaxed text-[#8FA0B5]">{m.body}</p>
              </article>
            ))}
          </div>
          <div className="mt-6 grid gap-4 md:grid-cols-2">
            <div className="rounded-2xl border border-[#232D3B] bg-[#141B24] p-5">
              <h3 className="mb-3 font-semibold">Privacy &amp; offline by design</h3>
              <ul className="space-y-2 text-sm text-[#8FA0B5]">
                {["No Firebase, no analytics, no ads, no accounts, no backend, no API keys", "No INTERNET, CAMERA or storage permission in the final APK", "Documents live in filesDir/documents/{id}; exports go through FileProvider (cache/exports only)", "Backups are ZIP files you create and keep"].map((t) => (
                  <li key={t} className="flex gap-2.5"><Check />{t}</li>
                ))}
              </ul>
            </div>
            <div className="rounded-2xl border border-amber-500/30 bg-amber-500/5 p-5">
              <h3 className="mb-3 font-semibold text-amber-200">Honest platform notes</h3>
              <ul className="space-y-2 text-sm text-amber-100/70">
                <li>• The document scanner and subject segmentation are Google Play services modules: they may need a one-time download. The app checks, shows progress, and falls back to gallery import. It never fakes a result.</li>
                <li>• OCR is bundled and works offline immediately.</li>
                <li>• There is no native perspective-crop fallback; the fallback is gallery import.</li>
                <li>• On Android 7–9, "Save" opens the system file dialog (writing to Downloads without a storage permission is only possible from Android 10).</li>
              </ul>
            </div>
          </div>
        </Section>

        <Section id="verification" eyebrow="Verification report" title="What was actually built and tested">
          <p className="-mt-3 mb-6 max-w-3xl text-[#8FA0B5]">
            The project was compiled in a real Android toolchain (JDK 17, Gradle 8.10.2, Android SDK 35). Nothing below is claimed unless the command ran.
          </p>
          <div className="grid gap-6 lg:grid-cols-[1.4fr_1fr]">
            <div className="rounded-2xl border border-[#232D3B] bg-[#141B24]">
              <div className="border-b border-[#232D3B] px-5 py-3 text-sm font-semibold text-teal-300">Executed and passed</div>
              <ul className="divide-y divide-[#232D3B]">
                {verified.map(([t, d]) => (
                  <li key={t} className="flex gap-3 px-5 py-3.5"><Check /><div><div className="text-sm font-medium">{t}</div><div className="text-sm text-[#8FA0B5]">{d}</div></div></li>
                ))}
              </ul>
            </div>
            <div className="space-y-6">
              <div className="rounded-2xl border border-amber-500/30 bg-amber-500/5">
                <div className="border-b border-amber-500/20 px-5 py-3 text-sm font-semibold text-amber-200">Not executed here</div>
                <ul className="space-y-2.5 px-5 py-4 text-sm text-amber-100/70">
                  {notRun.map((t) => <li key={t}>• {t}</li>)}
                </ul>
              </div>
              <div className="rounded-2xl border border-[#232D3B] bg-[#141B24]">
                <div className="border-b border-[#232D3B] px-5 py-3 text-sm font-semibold">Defects found and fixed</div>
                <ul className="divide-y divide-[#232D3B]">
                  {found.map(([t, d]) => (
                    <li key={t} className="px-5 py-3"><div className="text-sm font-medium">{t}</div><div className="text-[13px] leading-relaxed text-[#8FA0B5]">{d}</div></li>
                  ))}
                </ul>
              </div>
            </div>
          </div>
        </Section>

        <Section id="architecture" eyebrow="Architecture" title="Clean MVVM + Repository">
          <div className="grid gap-6 lg:grid-cols-2">
            <pre className="overflow-auto rounded-2xl border border-[#232D3B] bg-[#0E141B] p-5 font-mono text-[12px] leading-6 text-slate-300">{tree}</pre>
            <div className="space-y-4 text-sm leading-relaxed text-[#8FA0B5]">
              {[
                ["Room + FTS4", "An external-content FTS4 table (unicode61 tokenizer) mirrors document title, notes and combined OCR text. Room's generated triggers keep it in the same transaction as every write. Locked documents are filtered in SQL."],
                ["Storage", "Pages are decoded with inSampleSize + EXIF rotation, capped at 3000 px, written atomically as JPEG with a 400 px thumbnail. Edits write new file names, so image caches can never go stale."],
                ["Security", "PIN = PBKDF2-HMAC-SHA256, 120 000 iterations, 16-byte random salt, constant-time compare, 5-try lock-out. BiometricPrompt on a FragmentActivity. FLAG_SECURE while the vault is open; the session locks when the app is backgrounded."],
                ["Backup", "ZIP with manifest.json and pages/{id}/{file}.jpg. Restore stages to cache, whitelists entry names with a strict regex, caps entry count and bytes, then inserts under fresh IDs and rolls back on failure."],
                ["Migrations", "No destructive fallback. Schemas are exported and AppDatabase documents the explicit Migration strategy."],
              ].map(([t, d]) => (
                <div key={t} className="rounded-2xl border border-[#232D3B] bg-[#141B24] p-4"><div className="mb-1 font-semibold text-[#F3F6FA]">{t}</div>{d}</div>
              ))}
            </div>
          </div>
        </Section>

        <Section id="source" eyebrow="Complete source" title={`${sourceFiles.length} files · ${kotlinFiles} Kotlin sources · ${totalLines.toLocaleString()} lines`}>
          <div className="mb-5 flex flex-wrap items-center gap-3">
            <button onClick={download} className="rounded-xl bg-[#14B8A6] px-4 py-2.5 text-sm font-semibold text-[#042F2B] hover:bg-teal-300">Download everything as ZIP</button>
            <span className="text-sm text-[#8FA0B5]">Includes Gradle files, manifest, resources, tests and the GitHub Actions workflow.</span>
          </div>
          <SourceBrowser />
        </Section>

        <Section id="install" eyebrow="Get the app" title="Obtaining and installing the APK">
          <div className="grid gap-6 lg:grid-cols-2">
            <div className="rounded-2xl border border-[#232D3B] bg-[#141B24] p-6">
              <h3 className="mb-1 text-lg font-semibold">Option 1 — GitHub Actions (no tools needed)</h3>
              <p className="mb-4 text-sm text-[#8FA0B5]">Free, runs in the cloud, produces an installable debug APK.</p>
              <ol className="space-y-3 text-sm text-slate-300">
                {[
                  "Download the source ZIP above and unzip it. The folder PocketScanAI/ is the repository root.",
                  "Create a new GitHub repository and push the contents to the main branch.",
                  "Open Actions → Build APK → Run workflow (it also runs on every push to main).",
                  "When it finishes (≈ 5–10 min), open the run and download the artifact PocketScan-AI-Debug-APK (kept for 14 days).",
                  "Unzip it to get app-debug.apk.",
                ].map((t, i) => (
                  <li key={t} className="flex gap-3"><span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-teal-500/20 text-xs font-bold text-teal-300">{i + 1}</span>{t}</li>
                ))}
              </ol>
            </div>
            <div className="rounded-2xl border border-[#232D3B] bg-[#141B24] p-6">
              <h3 className="mb-1 text-lg font-semibold">Option 2 — build locally</h3>
              <p className="mb-4 text-sm text-[#8FA0B5]">JDK 17 + Android SDK 35 (Android Studio Ladybug or newer).</p>
              <pre className="overflow-auto rounded-xl border border-[#232D3B] bg-[#0E141B] p-4 font-mono text-[12px] leading-6 text-teal-200">{`cd PocketScanAI
echo "sdk.dir=/path/to/Android/sdk" > local.properties
gradle wrapper --gradle-version 8.10.2   # once
./gradlew testDebugUnitTest
./gradlew assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk`}</pre>
            </div>
          </div>
          <div className="mt-6 rounded-2xl border border-[#232D3B] bg-[#141B24] p-6">
            <h3 className="mb-3 text-lg font-semibold">Installing on your phone</h3>
            <ol className="grid gap-3 text-sm text-slate-300 sm:grid-cols-2 lg:grid-cols-4">
              {[
                "Copy app-debug.apk to the phone (USB, cloud drive or messaging).",
                "Open it from Files. When asked, allow “Install unknown apps” for that app.",
                "Tap Install, then Open. Android 7.0 (API 24) or newer is required.",
                "First scan: Google Play services may download the scanner module once. Gallery import and OCR work immediately.",
              ].map((t, i) => (
                <li key={t} className="rounded-xl border border-[#232D3B] bg-[#0E141B] p-4"><div className="mb-2 text-xs font-bold text-teal-300">STEP {i + 1}</div>{t}</li>
              ))}
            </ol>
            <p className="mt-4 text-xs text-[#8FA0B5]">Or with a USB cable and USB debugging on: <code className="rounded bg-[#0E141B] px-1.5 py-0.5 text-teal-200">adb install app-debug.apk</code>. The debug APK is signed with the standard debug key; sign your own release build before publishing.</p>
          </div>
        </Section>
      </main>

      <footer className="border-t border-[#232D3B] py-10 text-center text-sm text-[#8FA0B5]">
        <div className="font-semibold text-[#F3F6FA]">PocketScan AI · Version 1.0.0</div>
        <div className="mt-1">Built by Ghassan Bin Zia</div>
        <div className="mt-1 text-teal-400">100% Offline • Zero Ads • Zero Watermarks • No Data Tracking</div>
      </footer>
    </div>
  );
}
