/**
 * Single source of truth for every download link the portal shows.
 * The links point at the "latest release", so they keep working after every rebuild.
 */
export const REPO = "https://github.com/Ghassan-Gbz/Pocket-ai";
export const REPO_NAME = "Ghassan-Gbz/Pocket-ai";
export const APP_VERSION = "1.0.0";

/** Direct, permanent asset links (GitHub resolves "latest" to the newest release). */
export const APK_RELEASE = `${REPO}/releases/latest/download/PocketScan-AI-release-1.0.0.apk`;
export const APK_DEBUG = `${REPO}/releases/latest/download/PocketScan-AI-debug-1.0.0.apk`;
export const APK_CHECKSUMS = `${REPO}/releases/latest/download/SHA256SUMS.txt`;
export const BUILD_REPORT = `${REPO}/releases/latest/download/build-report.txt`;
export const RELEASE_PAGE = `${REPO}/releases/latest`;
export const ALL_RELEASES = `${REPO}/releases`;
export const WORKFLOW_PAGE = `${REPO}/actions/workflows/build-apk.yml`;

/**
 * Facts produced by the CI job that assembled the published APKs
 * (release body carries the exact SHA-256 of each build; sizes are stable across rebuilds).
 */
export const BUILD = {
  unitTests: 45,
  releaseSize: "43.4 MB",
  debugSize: "59.9 MB",
  minSdk: "24 (Android 7.0)",
  targetSdk: "35",
  permissions: ["USE_BIOMETRIC", "USE_FINGERPRINT"],
};
