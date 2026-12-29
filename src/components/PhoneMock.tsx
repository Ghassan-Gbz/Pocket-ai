const docs = [
  { t: "Electricity bill", m: "2 pages • 1.2 MB", tone: "from-amber-200/90 to-amber-50" },
  { t: "CNIC – Front & Back", m: "1 page • 640 KB", tone: "from-sky-200/90 to-sky-50" },
  { t: "Lecture notes", m: "8 pages • 3.4 MB", tone: "from-emerald-200/90 to-emerald-50" },
  { t: "Lunch receipt", m: "1 page • 380 KB", tone: "from-rose-200/90 to-rose-50" },
];

function Thumb({ tone }: { tone: string }) {
  return (
    <div className={`aspect-[4/5] w-full rounded-t-2xl bg-gradient-to-br ${tone} p-3`}>
      <div className="space-y-1.5">
        <div className="h-1.5 w-2/3 rounded bg-slate-700/40" />
        {Array.from({ length: 7 }).map((_, i) => (
          <div key={i} className="h-1 rounded bg-slate-700/20" style={{ width: `${95 - ((i * 13) % 40)}%` }} />
        ))}
      </div>
    </div>
  );
}

export default function PhoneMock() {
  return (
    <div className="relative mx-auto w-[290px] rounded-[2.6rem] border border-[#2a3646] bg-[#0B0F14] p-2.5 shadow-[0_30px_80px_-20px_rgba(20,184,166,0.35)]">
      <div className="absolute left-1/2 top-3 h-4 w-20 -translate-x-1/2 rounded-full bg-black" />
      <div className="relative h-[560px] overflow-hidden rounded-[2.1rem] bg-[#0B0F14]">
        <div className="px-4 pb-2 pt-9">
          <div className="flex items-center gap-2.5">
            <div className="flex h-8 w-8 items-center justify-center rounded-[10px] bg-[#14B8A6]">
              <svg viewBox="0 0 24 24" className="h-4.5 w-4.5" fill="none" stroke="#042F2B" strokeWidth="2.4" strokeLinecap="round">
                <path d="M4 9V6a2 2 0 0 1 2-2h3M15 4h3a2 2 0 0 1 2 2v3M20 15v3a2 2 0 0 1-2 2h-3M9 20H6a2 2 0 0 1-2-2v-3M7 12h10" />
              </svg>
            </div>
            <div>
              <div className="text-[15px] font-semibold leading-none text-[#F3F6FA]">PocketScan AI</div>
              <div className="mt-0.5 text-[9px] font-medium text-[#14B8A6]">Private • Offline</div>
            </div>
          </div>
          <div className="mt-3 rounded-2xl border border-[#232D3B] bg-[#141B24] px-3 py-2 text-[11px] text-[#8FA0B5]">Search titles, names, totals, CNIC…</div>
          <div className="mt-2.5 flex gap-1.5 overflow-hidden">
            {["All 12", "Receipts 3", "IDs & CNIC 2", "Bills 4"].map((c, i) => (
              <span key={c} className={`shrink-0 rounded-full border px-2.5 py-1 text-[10px] font-semibold ${i === 0 ? "border-transparent bg-[#14B8A6] text-[#042F2B]" : "border-[#232D3B] bg-[#141B24] text-[#F3F6FA]"}`}>{c}</span>
            ))}
          </div>
        </div>
        <div className="grid grid-cols-2 gap-2.5 px-4 pt-1">
          {docs.map((d) => (
            <div key={d.t} className="overflow-hidden rounded-2xl border border-[#232D3B] bg-[#141B24]">
              <Thumb tone={d.tone} />
              <div className="px-2.5 py-2">
                <div className="truncate text-[11px] font-semibold text-[#F3F6FA]">{d.t}</div>
                <div className="truncate text-[9px] text-[#8FA0B5]">{d.m}</div>
              </div>
            </div>
          ))}
        </div>
        <div className="absolute bottom-[68px] right-4 flex h-12 w-12 items-center justify-center rounded-[18px] bg-[#14B8A6] text-2xl font-light text-[#042F2B] shadow-lg">+</div>
        <div className="absolute inset-x-0 bottom-0 flex justify-around border-t border-[#232D3B] bg-[#141B24] px-2 pb-3 pt-2 text-[9px] text-[#8FA0B5]">
          {["Documents", "Tools", "Vault", "Settings"].map((n, i) => (
            <div key={n} className="flex flex-col items-center gap-1">
              <span className={`h-5 w-10 rounded-full ${i === 0 ? "bg-[#0F3D3A]" : ""}`} />
              <span className={i === 0 ? "font-semibold text-[#14B8A6]" : ""}>{n}</span>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
