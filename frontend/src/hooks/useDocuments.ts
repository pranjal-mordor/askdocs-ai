import { useCallback, useEffect, useState } from "react";
import { listDocuments } from "../services/documentsService";
import { ApiError, NetworkError } from "../services/httpClient";
import type { DocumentResponse } from "../types/api";

interface UseDocumentsResult {
  documents: DocumentResponse[];
  loading: boolean;
  error: string | null;
  reload: () => void;
  upsertDocument: (document: DocumentResponse) => void;
  removeDocument: (documentId: string) => void;
}

/** Owns the document list: initial load plus local mutations from upload/poll/delete. */
export function useDocuments(): UseDocumentsResult {
  const [documents, setDocuments] = useState<DocumentResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [reloadToken, setReloadToken] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);

    listDocuments()
      .then((result) => {
        if (!cancelled) {
          setDocuments(result);
        }
      })
      .catch((err: unknown) => {
        if (!cancelled) {
          setError(describeListError(err));
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [reloadToken]);

  const reload = useCallback(() => setReloadToken((token) => token + 1), []);

  const upsertDocument = useCallback((document: DocumentResponse) => {
    setDocuments((current) => {
      const index = current.findIndex((doc) => doc.id === document.id);
      if (index === -1) {
        return [document, ...current];
      }
      const next = [...current];
      next[index] = document;
      return next;
    });
  }, []);

  const removeDocument = useCallback((documentId: string) => {
    setDocuments((current) => current.filter((doc) => doc.id !== documentId));
  }, []);

  return { documents, loading, error, reload, upsertDocument, removeDocument };
}

function describeListError(err: unknown): string {
  if (err instanceof NetworkError) {
    return "Unable to reach the backend.";
  }
  if (err instanceof ApiError) {
    return "Unable to load documents.";
  }
  return "Unable to load documents.";
}
