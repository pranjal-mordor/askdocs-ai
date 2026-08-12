import { useCallback, useRef, useState } from "react";
import { askQuestion } from "../services/chatService";
import { ApiError, NetworkError } from "../services/httpClient";
import type { CitationResponse } from "../types/api";

export interface ChatMessage {
  id: string;
  question: string;
  status: "pending" | "done" | "error";
  answer: string | null;
  citations: CitationResponse[];
  errorMessage: string | null;
}

interface UseChatCallbacks {
  /** The document no longer exists server-side (404). */
  onDocumentUnavailable: () => void;
  /** The document is no longer READY server-side (409). */
  onDocumentNotReady: () => void;
}

interface UseChatResult {
  messages: ChatMessage[];
  sending: boolean;
  /** Resolves true on success (caller may clear its input), false otherwise. */
  submit: (question: string) => Promise<boolean>;
}

/** Chat state for a single document. Callers reset this by remounting on documentId change. */
export function useChat(documentId: string, callbacks: UseChatCallbacks): UseChatResult {
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [sending, setSending] = useState(false);
  const sendingRef = useRef(false);
  const callbacksRef = useRef(callbacks);
  callbacksRef.current = callbacks;

  const submit = useCallback(
    async (question: string): Promise<boolean> => {
      const trimmed = question.trim();
      if (!trimmed || sendingRef.current) {
        return false;
      }

      sendingRef.current = true;
      setSending(true);

      const messageId = crypto.randomUUID();
      setMessages((current) => [
        ...current,
        { id: messageId, question: trimmed, status: "pending", answer: null, citations: [], errorMessage: null },
      ]);

      try {
        const response = await askQuestion(documentId, trimmed);
        setMessages((current) =>
          current.map((message) =>
            message.id === messageId
              ? { ...message, status: "done", answer: response.answer, citations: response.citations }
              : message,
          ),
        );
        return true;
      } catch (err) {
        if (err instanceof ApiError && err.status === 404) {
          callbacksRef.current.onDocumentUnavailable();
        } else if (err instanceof ApiError && err.status === 409) {
          callbacksRef.current.onDocumentNotReady();
        }

        const errorMessage = describeChatError(err);
        setMessages((current) =>
          current.map((message) =>
            message.id === messageId ? { ...message, status: "error", errorMessage } : message,
          ),
        );
        return false;
      } finally {
        sendingRef.current = false;
        setSending(false);
      }
    },
    [documentId],
  );

  return { messages, sending, submit };
}

function describeChatError(err: unknown): string {
  if (err instanceof NetworkError) {
    return "Unable to reach the backend.";
  }
  if (err instanceof ApiError) {
    if (err.status === 400) {
      return "Please enter a valid question.";
    }
    if (err.status === 404) {
      return "This document is no longer available.";
    }
    if (err.status === 409) {
      return "This document is not ready for questions yet.";
    }
    return "Something went wrong while generating the answer. Please try again.";
  }
  return "Something went wrong while generating the answer. Please try again.";
}
