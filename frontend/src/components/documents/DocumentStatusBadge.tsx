import type { DocumentStatus } from "../../types/api";

const LABEL: Record<DocumentStatus, string> = {
  UPLOADING: "Uploading…",
  PROCESSING: "Processing…",
  READY: "Ready",
  FAILED: "Failed",
};

const CLASS_NAME: Record<DocumentStatus, string> = {
  UPLOADING: "bg-slate-100 text-slate-600",
  PROCESSING: "bg-amber-100 text-amber-700",
  READY: "bg-emerald-100 text-emerald-700",
  FAILED: "bg-red-100 text-red-700",
};

const DOT_CLASS: Record<DocumentStatus, string> = {
  UPLOADING: "bg-slate-400",
  PROCESSING: "bg-amber-500",
  READY: "bg-emerald-500",
  FAILED: "bg-red-500",
};

export function DocumentStatusBadge({ status }: { status: DocumentStatus }) {
  return (
    <span
      className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-xs font-medium ${CLASS_NAME[status]}`}
    >
      <span className={`h-1.5 w-1.5 rounded-full ${DOT_CLASS[status]}`} aria-hidden="true" />
      {LABEL[status]}
    </span>
  );
}
