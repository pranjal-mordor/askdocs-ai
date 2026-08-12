import { DocumentIcon } from "../icons";

export function EmptyDocumentState() {
  return (
    <div className="px-4 py-10 text-center">
      <DocumentIcon className="mx-auto h-8 w-8 text-slate-300" />
      <p className="mt-3 text-sm font-medium text-slate-600">No documents yet</p>
      <p className="mt-1 text-sm text-slate-500">Upload one to get started.</p>
    </div>
  );
}
