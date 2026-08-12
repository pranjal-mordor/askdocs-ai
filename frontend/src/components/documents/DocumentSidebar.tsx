import type { DocumentResponse } from "../../types/api";
import { DocumentList } from "./DocumentList";
import { UploadButton } from "./UploadButton";
import { UploadIcon } from "../icons";

interface DocumentSidebarProps {
  documents: DocumentResponse[];
  loading: boolean;
  listError: string | null;
  onRetryList: () => void;
  selectedDocumentId: string | null;
  deletingDocumentId: string | null;
  onSelectDocument: (documentId: string) => void;
  onDeleteDocument: (documentId: string) => void;
  uploading: boolean;
  uploadError: string | null;
  deleteError: string | null;
  onFileSelected: (file: File) => void;
}

export function DocumentSidebar({
  documents,
  loading,
  listError,
  onRetryList,
  selectedDocumentId,
  deletingDocumentId,
  onSelectDocument,
  onDeleteDocument,
  uploading,
  uploadError,
  deleteError,
  onFileSelected,
}: DocumentSidebarProps) {
  return (
    <div className="flex h-full flex-col">
      <div className="flex shrink-0 items-center justify-between px-4 pb-3 pt-4">
        <h2 className="text-sm font-semibold uppercase tracking-wide text-slate-500">Documents</h2>
        {!loading && !listError ? (
          <span className="rounded-full bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-500">
            {documents.length}
          </span>
        ) : null}
      </div>

      <div className="shrink-0 space-y-2 border-b border-slate-100 px-4 pb-4">
        <div className="rounded-lg border border-dashed border-slate-300 bg-slate-50/70 p-3">
          <div className="mb-2 flex items-center gap-2 text-slate-400">
            <UploadIcon className="h-4 w-4" />
            <span className="text-xs font-medium text-slate-500">PDF, DOCX, TXT, or MD · up to 25 MB</span>
          </div>
          <UploadButton uploading={uploading} onFileSelected={onFileSelected} />
        </div>
        {uploadError ? <p className="text-xs text-red-600">{uploadError}</p> : null}
        {deleteError ? <p className="text-xs text-red-600">{deleteError}</p> : null}
      </div>

      <div className="flex-1 overflow-y-auto">
        {loading ? (
          <p className="px-4 py-6 text-sm text-slate-500">Loading documents…</p>
        ) : listError ? (
          <div className="px-4 py-6 text-sm">
            <p className="text-red-600">{listError}</p>
            <button type="button" onClick={onRetryList} className="mt-2 font-medium text-slate-700 hover:underline">
              Retry
            </button>
          </div>
        ) : (
          <DocumentList
            documents={documents}
            selectedDocumentId={selectedDocumentId}
            deletingDocumentId={deletingDocumentId}
            onSelect={onSelectDocument}
            onDelete={onDeleteDocument}
          />
        )}
      </div>
    </div>
  );
}
