// Every file of the Android project is embedded at build time so it can be browsed and downloaded from the page.
const raw = import.meta.glob(
  [
    "../../PocketScanAI/**/*.{kt,kts,xml,toml,properties,pro,yml,md}",
    "../../PocketScanAI/app/schemas/**/*.json",
    "../../PocketScanAI/.github/**/*.yml",
    "!../../PocketScanAI/**/build/**",
    "!../../PocketScanAI/**/.gradle/**",
    "!../../PocketScanAI/local.properties",
  ],
  { query: "?raw", import: "default", eager: true }
) as Record<string, string>;

export interface SourceFile {
  path: string;
  content: string;
  lines: number;
}

export const sourceFiles: SourceFile[] = Object.entries(raw)
  .map(([key, content]) => {
    const path = key.replace("../../PocketScanAI/", "");
    return { path, content, lines: content.split("\n").length };
  })
  .sort((a, b) => a.path.localeCompare(b.path));

export const totalLines = sourceFiles.reduce((n, f) => n + f.lines, 0);
export const kotlinFiles = sourceFiles.filter((f) => f.path.endsWith(".kt")).length;
