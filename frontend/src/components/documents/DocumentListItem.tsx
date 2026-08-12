import { useState } from "react";
import type { DocumentResponse } from "../../types/api";
import { DocumentStatusBadge } from "./DocumentStatusBadge";
import { TrashIcon } from "../icons";
import { formatRelativeTime } from "../../utils/formatRelativeTime";

interface DocumentListItemProps {
  document: DocumentResponse;
  selected: boolean;
  deleting: boolean;
  onSelect: () => void;
  onDelete: () => void;
}

export function DocumentListItem({ document, selected, deleting, onSelect, onDelete }: DocumentListItemProps) {
  const [confirmingDelete, setConfirmingDelete] = useState(false);
  const selectable = document.status === "READY";

  return (
    <li
      className={`group rounded-lg border px-3 py-2.5 transition-colors ${
        selected
          ? "border-slate-200 bg-slate-100"
          : "border-transparent hover:border-slate-200 hover:bg-slate-50"
      }`}
    >
      <div className="flex items-start gap-2">
        <button
          type="button"
          onClick={onSelect}
          disabled={!selectable}
          aria-current={selected ? "true" : undefined}
          className={`min-w-0 flex-1 text-left ${selectable ? "cursor-pointer" : "cursor-default opacity-70"}`}
        >
          <p className="truncate text-sm font-semibold text-slate-900" title={document.originalFilename}>
            {document.originalFilename}
          </p>
          <div className="mt-1.5 flex items-center gap-2">
            <DocumentStatusBadge status={document.status} />
            <span className="text-xs text-slate-500">{formatRelativeTime(document.uploadedAt)}</span>
          </div>
        </button>

        {!deleting && !confirmingDelete ? (
          <button
            type="button"
            onClick={() => setConfirmingDelete(true)}
            aria-label="Delete document"
            className="shrink-0 rounded-md p-1.5 text-slate-400 opacity-0 transition-opacity hover:bg-red-50 hover:text-red-600 focus:opacity-100 group-hover:opacity-100 group-focus-within:opacity-100"
          >
            <TrashIcon className="h-4 w-4" />
          </button>
        ) : null}
      </div>

      {deleting ? (
        <p className="mt-2 text-xs text-slate-500">Deleting…</p>
      ) : confirmingDelete ? (
        <div className="mt-2 flex items-center gap-3 text-xs">
          <span className="text-slate-500">Delete this document?</span>
          <button type="button" onClick={onDelete} className="font-medium text-red-600 hover:underline">
            Confirm
          </button>
          <button
            type="button"
            onClick={() => setConfirmingDelete(false)}
            className="font-medium text-slate-500 hover:underline"
          >
            Cancel
          </button>
        </div>
      ) : null}
    </li>
  );
}
