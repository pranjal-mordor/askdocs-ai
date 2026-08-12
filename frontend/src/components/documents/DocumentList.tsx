import type { DocumentResponse } from "../../types/api";
import { DocumentListItem } from "./DocumentListItem";
import { EmptyDocumentState } from "./EmptyDocumentState";

interface DocumentListProps {
  documents: DocumentResponse[];
  selectedDocumentId: string | null;
  deletingDocumentId: string | null;
  onSelect: (documentId: string) => void;
  onDelete: (documentId: string) => void;
}

export function DocumentList({ documents, selectedDocumentId, deletingDocumentId, onSelect, onDelete }: DocumentListProps) {
  if (documents.length === 0) {
    return <EmptyDocumentState />;
  }

  return (
    <ul className="space-y-1 px-2 py-2">
      {documents.map((document) => (
        <DocumentListItem
          key={document.id}
          document={document}
          selected={document.id === selectedDocumentId}
          deleting={document.id === deletingDocumentId}
          onSelect={() => onSelect(document.id)}
          onDelete={() => onDelete(document.id)}
        />
      ))}
    </ul>
  );
}
