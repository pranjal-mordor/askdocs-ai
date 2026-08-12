import { useBackendHealth, type BackendHealthStatus } from "../../hooks/useBackendHealth";

const STATUS_LABEL: Record<BackendHealthStatus, string> = {
  checking: "Checking…",
  up: "Online",
  unavailable: "Unavailable",
};

const STATUS_PILL_CLASS: Record<BackendHealthStatus, string> = {
  checking: "border-slate-200 bg-slate-50 text-slate-500",
  up: "border-emerald-200 bg-emerald-50 text-emerald-700",
  unavailable: "border-red-200 bg-red-50 text-red-700",
};

const STATUS_DOT_CLASS: Record<BackendHealthStatus, string> = {
  checking: "bg-slate-400",
  up: "bg-emerald-500",
  unavailable: "bg-red-500",
};

export function AppHeader() {
  const health = useBackendHealth();

  return (
    <header className="flex h-16 shrink-0 items-center justify-between border-b border-slate-200 bg-white px-6 shadow-[0_1px_0_rgba(15,23,42,0.03)]">
      <div className="flex items-center gap-3">
        <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-slate-900 text-sm font-semibold text-white">
          A
        </div>
        <div className="leading-tight">
          <p className="text-[15px] font-semibold tracking-tight text-slate-900">AskDocs AI</p>
          <p className="hidden text-xs text-slate-500 sm:block">Document intelligence workspace</p>
        </div>
      </div>

      <div
        className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-medium ${STATUS_PILL_CLASS[health]}`}
      >
        <span className={`h-1.5 w-1.5 rounded-full ${STATUS_DOT_CLASS[health]}`} aria-hidden="true" />
        {STATUS_LABEL[health]}
      </div>
    </header>
  );
}
