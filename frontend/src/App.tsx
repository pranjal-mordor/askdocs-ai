import { useCallback, useState } from "react";
import { AppShell } from "./components/layout/AppShell";
import { DocumentSidebar } from "./components/documents/DocumentSidebar";
import { EmptyWorkspace } from "./components/workspace/EmptyWorkspace";
import { ChatWorkspace } from "./components/chat/ChatWorkspace";
import { useDocuments } from "./hooks/useDocuments";
import { useDocumentProcessing } from "./hooks/useDocumentProcessing";
import { deleteDocument, uploadDocument } from "./services/documentsService";
import { ApiError, NetworkError } from "./services/httpClient";
import { validateFile } from "./utils/fileValidation";
import type { DocumentResponse } from "./types/api";

function App() {
  const { documents, loading, error: listError, reload, upsertDocument, removeDocument } = useDocuments();

  const [selectedDocumentId, setSelectedDocumentId] = useState<string | null>(null);
  const [processingDocumentId, setProcessingDocumentId] = useState<string | null>(null);
  const [uploading, setUploading] = useState(false);
  const [uploadError, setUploadError] = useState<string | null>(null);
  const [deletingDocumentId, setDeletingDocumentId] = useState<string | null>(null);
  const [deleteError, setDeleteError] = useState<string | null>(null);

  useDocumentProcessing(processingDocumentId, {
    onUpdate: upsertDocument,
    onSettled: (document) => {
      setProcessingDocumentId(null);
      if (document.status === "READY") {
        setSelectedDocumentId(document.id);
      }
    },
    onGiveUp: () => setProcessingDocumentId(null),
  });

  const handleFileSelected = useCallback(
    async (file: File) => {
      setUploadError(null);

      const validationError = validateFile(file);
      if (validationError) {
        setUploadError(validationError);
        return;
      }

      setUploading(true);
      try {
        const response = await uploadDocument(file);

        const placeholder: DocumentResponse = {
          id: response.documentId,
          originalFilename: file.name,
          contentType: file.type || "application/octet-stream",
          fileSize: file.size,
          pageCount: null,
          status: response.status,
          uploadedAt: new Date().toISOString(),
          updatedAt: new Date().toISOString(),
        };
        upsertDocument(placeholder);
        setProcessingDocumentId(response.documentId);
      } catch (err) {
        setUploadError(describeUploadError(err));
        // A processing failure can create a FAILED document server-side even though this request
        // itself errored; refresh the list so it doesn't stay invisible to the user.
        reload();
      } finally {
        setUploading(false);
      }
    },
    [reload, upsertDocument],
  );

  const handleSelectDocument = useCallback(
    (documentId: string) => {
      const document = documents.find((doc) => doc.id === documentId);
      if (document?.status === "READY") {
        setSelectedDocumentId(documentId);
      }
    },
    [documents],
  );

  const handleDeleteDocument = useCallback(
    async (documentId: string) => {
      setDeleteError(null);
      setDeletingDocumentId(documentId);
      try {
        await deleteDocument(documentId);
        removeDocument(documentId);
        setSelectedDocumentId((current) => (current === documentId ? null : current));
        setProcessingDocumentId((current) => (current === documentId ? null : current));
      } catch (err) {
        setDeleteError(describeDeleteError(err));
      } finally {
        setDeletingDocumentId(null);
      }
    },
    [removeDocument],
  );

  const selectedDocument = documents.find((doc) => doc.id === selectedDocumentId) ?? null;

  const handleChatDocumentUnavailable = useCallback(() => {
    reload();
    setSelectedDocumentId(null);
  }, [reload]);

  const handleChatDocumentNotReady = useCallback(() => {
    reload();
  }, [reload]);

  return (
    <AppShell
      sidebar={
        <DocumentSidebar
          documents={documents}
          loading={loading}
          listError={listError}
          onRetryList={reload}
          selectedDocumentId={selectedDocumentId}
          deletingDocumentId={deletingDocumentId}
          onSelectDocument={handleSelectDocument}
          onDeleteDocument={handleDeleteDocument}
          uploading={uploading}
          uploadError={uploadError}
          deleteError={deleteError}
          onFileSelected={handleFileSelected}
        />
      }
    >
      {selectedDocument ? (
        <ChatWorkspace
          key={selectedDocument.id}
          document={selectedDocument}
          onDocumentUnavailable={handleChatDocumentUnavailable}
          onDocumentNotReady={handleChatDocumentNotReady}
        />
      ) : (
        <EmptyWorkspace />
      )}
    </AppShell>
  );
}

function describeUploadError(err: unknown): string {
  if (err instanceof NetworkError) {
    return "Unable to reach the backend.";
  }
  if (err instanceof ApiError) {
    if (err.status === 400 || err.status === 413 || err.status === 415) {
      return err.errorResponse?.message ?? "Upload failed.";
    }
    return "Upload failed.";
  }
  return "Upload failed.";
}

function describeDeleteError(err: unknown): string {
  if (err instanceof NetworkError) {
    return "Unable to reach the backend.";
  }
  return "Unable to delete document.";
}

export default App;
