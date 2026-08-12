import { useEffect, useRef } from "react";
import { getDocument } from "../services/documentsService";
import type { DocumentResponse } from "../types/api";

const POLL_INTERVAL_MS = 1000;
const MAX_POLL_ATTEMPTS = 60;

const PENDING_STATUSES = new Set(["UPLOADING", "PROCESSING"]);

interface UseDocumentProcessingCallbacks {
  /** Called with the latest known document state on every successful poll. */
  onUpdate: (document: DocumentResponse) => void;
  /** Called once, when the document reaches READY or FAILED. */
  onSettled: (document: DocumentResponse) => void;
  /** Called if polling stops without reaching a terminal status (request failure or timeout). */
  onGiveUp: () => void;
}

/**
 * Polls GET /api/documents/{documentId} while status is UPLOADING or PROCESSING, stopping at
 * READY/FAILED. Ingestion is currently synchronous server-side, so this usually settles on the
 * first poll - the loop exists so the UI stays correct if that ever changes.
 */
export function useDocumentProcessing(documentId: string | null, callbacks: UseDocumentProcessingCallbacks): void {
  const callbacksRef = useRef(callbacks);
  callbacksRef.current = callbacks;

  useEffect(() => {
    if (!documentId) {
      return;
    }

    let cancelled = false;
    let attempts = 0;
    let timeoutId: ReturnType<typeof setTimeout> | undefined;

    async function poll(id: string) {
      attempts += 1;
      try {
        const document = await getDocument(id);
        if (cancelled) {
          return;
        }
        callbacksRef.current.onUpdate(document);

        if (!PENDING_STATUSES.has(document.status)) {
          callbacksRef.current.onSettled(document);
          return;
        }

        if (attempts >= MAX_POLL_ATTEMPTS) {
          callbacksRef.current.onGiveUp();
          return;
        }

        timeoutId = setTimeout(() => poll(id), POLL_INTERVAL_MS);
      } catch {
        if (!cancelled) {
          callbacksRef.current.onGiveUp();
        }
      }
    }

    poll(documentId);

    return () => {
      cancelled = true;
      if (timeoutId) {
        clearTimeout(timeoutId);
      }
    };
  }, [documentId]);
}
