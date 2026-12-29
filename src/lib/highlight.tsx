import type { ReactNode } from "react";

const KOTLIN_KEYWORDS = new Set(
  "package import class object interface fun val var if else when for while do return in is as try catch finally throw null true false this super override private public internal protected open abstract sealed data enum companion const lateinit suspend inline crossinline reified by typealias init constructor get set where out vararg".split(" ")
);

const rules: { re: RegExp; cls: string }[] = [
  { re: /^\/\*[\s\S]*?\*\//, cls: "text-slate-500 italic" },
  { re: /^\/\/[^\n]*/, cls: "text-slate-500 italic" },
  { re: /^<!--[\s\S]*?-->/, cls: "text-slate-500 italic" },
  { re: /^"""[\s\S]*?"""/, cls: "text-amber-300" },
  { re: /^"(?:\\.|[^"\\\n])*"/, cls: "text-amber-300" },
  { re: /^@[A-Za-z_][A-Za-z0-9_]*/, cls: "text-fuchsia-300" },
  { re: /^\b\d[\d_.]*[fFLdD]?\b/, cls: "text-orange-300" },
];

/** Tiny dependency-free highlighter good enough for Kotlin / Gradle / XML. */
export function highlight(code: string): ReactNode[] {
  const out: ReactNode[] = [];
  let i = 0;
  let plain = "";
  let key = 0;
  const flush = () => { if (plain) { out.push(plain); plain = ""; } };
  while (i < code.length) {
    const rest = code.slice(i);
    let matched = false;
    for (const r of rules) {
      const m = r.re.exec(rest);
      if (m) {
        flush();
        out.push(<span key={key++} className={r.cls}>{m[0]}</span>);
        i += m[0].length;
        matched = true;
        break;
      }
    }
    if (matched) continue;
    const w = /^[A-Za-z_][A-Za-z0-9_]*/.exec(rest);
    if (w) {
      if (KOTLIN_KEYWORDS.has(w[0])) { flush(); out.push(<span key={key++} className="text-teal-300">{w[0]}</span>); }
      else if (/^[A-Z]/.test(w[0])) { flush(); out.push(<span key={key++} className="text-cyan-200">{w[0]}</span>); }
      else plain += w[0];
      i += w[0].length;
      continue;
    }
    plain += code[i];
    i++;
  }
  flush();
  return out;
}
