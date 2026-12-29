import { useMemo, useState } from "react";
import { sourceFiles } from "../lib/sources";
import { highlight } from "../lib/highlight";

export default function SourceBrowser() {
  const [selected, setSelected] = useState("app/src/main/java/com/gbz/pocketscan/data/local/DocumentDao.kt");
  const [filter, setFilter] = useState("");
  const [copied, setCopied] = useState(false);

  const files = useMemo(() => {
    const q = filter.trim().toLowerCase();
    return q ? sourceFiles.filter((f) => f.path.toLowerCase().includes(q)) : sourceFiles;
  }, [filter]);

  const groups = useMemo(() => {
    const map = new Map<string, typeof files>();
    for (const f of files) {
      const idx = f.path.lastIndexOf("/");
      const dir = idx === -1 ? "(root)" : f.path.slice(0, idx).replace("app/src/main/java/com/gbz/pocketscan", "…/pocketscan");
      map.set(dir, [...(map.get(dir) ?? []), f]);
    }
    return [...map.entries()];
  }, [files]);

  const current = sourceFiles.find((f) => f.path === selected) ?? sourceFiles[0];
  const rendered = useMemo(() => highlight(current.content), [current]);

  const copy = async () => {
    try {
      await navigator.clipboard.writeText(current.content);
      setCopied(true);
      setTimeout(() => setCopied(false), 1500);
    } catch {
      setCopied(false);
    }
  };

  return (
    <div className="grid overflow-hidden rounded-2xl border border-[#232D3B] bg-[#0E141B] lg:grid-cols-[320px_1fr]">
      <div className="flex max-h-[640px] flex-col border-b border-[#232D3B] lg:border-b-0 lg:border-r">
        <div className="p-3">
          <input
            value={filter}
            onChange={(e) => setFilter(e.target.value)}
            placeholder={`Filter ${sourceFiles.length} files…`}
            className="w-full rounded-xl border border-[#232D3B] bg-[#141B24] px-3 py-2 text-sm text-slate-200 outline-none placeholder:text-slate-500 focus:border-teal-500"
          />
        </div>
        <div className="flex-1 overflow-auto pb-3">
          {groups.map(([dir, list]) => (
            <div key={dir} className="mb-2">
              <div className="truncate px-4 py-1 text-[11px] font-semibold uppercase tracking-wide text-slate-500">{dir}</div>
              {list.map((f) => (
                <button
                  key={f.path}
                  onClick={() => setSelected(f.path)}
                  className={`flex w-full items-center justify-between gap-2 px-4 py-1.5 text-left text-sm transition-colors ${
                    f.path === current.path ? "bg-teal-500/15 text-teal-300" : "text-slate-300 hover:bg-white/5"
                  }`}
                >
                  <span className="truncate">{f.path.split("/").pop()}</span>
                  <span className="shrink-0 text-[11px] text-slate-500">{f.lines}</span>
                </button>
              ))}
            </div>
          ))}
          {files.length === 0 && <p className="px-4 py-6 text-sm text-slate-500">No files match.</p>}
        </div>
      </div>
      <div className="min-w-0">
        <div className="flex items-center justify-between gap-3 border-b border-[#232D3B] px-4 py-2.5">
          <div className="min-w-0">
            <div className="truncate font-mono text-xs text-slate-300">{current.path}</div>
            <div className="text-[11px] text-slate-500">{current.lines} lines</div>
          </div>
          <button onClick={copy} className="shrink-0 rounded-lg border border-[#232D3B] px-3 py-1.5 text-xs font-medium text-slate-200 hover:border-teal-500 hover:text-teal-300">
            {copied ? "Copied" : "Copy file"}
          </button>
        </div>
        <div className="flex max-h-[580px] overflow-auto font-mono text-[12.5px] leading-6">
          <pre className="select-none border-r border-[#1b2430] px-3 py-3 text-right text-slate-600">
            {Array.from({ length: current.lines }, (_, i) => i + 1).join("\n")}
          </pre>
          <pre className="px-4 py-3 text-slate-200">{rendered}</pre>
        </div>
      </div>
    </div>
  );
}
