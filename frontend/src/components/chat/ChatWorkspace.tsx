import { useRef, useState } from "react";
import type { DocumentResponse } from "../../types/api";
import { DocumentStatusBadge } from "../documents/DocumentStatusBadge";
import { DocumentIcon } from "../icons";
import { useChat } from "../../hooks/useChat";
import { ChatMessage } from "./ChatMessage";
import { ChatEmptyState } from "./ChatEmptyState";
import { QuestionComposer } from "./QuestionComposer";

interface ChatWorkspaceProps {
  document: DocumentResponse;
  onDocumentUnavailable: () => void;
  onDocumentNotReady: () => void;
}

export function ChatWorkspace({ document, onDocumentUnavailable, onDocumentNotReady }: ChatWorkspaceProps) {
  const { messages, sending, submit } = useChat(document.id, { onDocumentUnavailable, onDocumentNotReady });
  const [inputValue, setInputValue] = useState("");
  const textareaRef = useRef<HTMLTextAreaElement>(null);
  const isReady = document.status === "READY";

  async function handleAsk() {
    const succeeded = await submit(inputValue);
    if (succeeded) {
      setInputValue("");
    }
    textareaRef.current?.focus();
  }

  return (
    <div className="flex h-full flex-col">
      <div className="flex shrink-0 items-center gap-3 border-b border-slate-200 bg-white px-6 py-3.5">
        <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-md bg-slate-100">
          <DocumentIcon className="h-4 w-4 text-slate-500" />
        </div>
        <div className="min-w-0 flex-1">
          <p className="truncate text-sm font-semibold text-slate-900" title={document.originalFilename}>
            {document.originalFilename}
          </p>
          <div className="mt-0.5 flex items-center gap-1.5">
            {fileTypeLabel(document) ? (
              <span className="text-xs font-medium uppercase tracking-wide text-slate-400">
                {fileTypeLabel(document)}
              </span>
            ) : null}
          </div>
        </div>
        <DocumentStatusBadge status={document.status} />
      </div>

      <div className="flex-1 overflow-y-auto bg-slate-50/60 px-6 py-5">
        {!isReady ? (
          <div className="flex h-full flex-col items-center justify-center text-center">
            <p className="text-sm font-medium text-slate-600">{notReadyMessage(document.status)}</p>
          </div>
        ) : messages.length === 0 ? (
          <ChatEmptyState onExampleSelected={setInputValue} />
        ) : (
          <div className="space-y-6" aria-live="polite" aria-busy={sending}>
            {messages.map((message) => (
              <ChatMessage key={message.id} message={message} />
            ))}
          </div>
        )}
      </div>

      {isReady ? (
        <QuestionComposer ref={textareaRef} value={inputValue} onChange={setInputValue} onSubmit={handleAsk} disabled={sending} />
      ) : null}
    </div>
  );
}

function fileTypeLabel(document: DocumentResponse): string | null {
  const type = document.contentType.toLowerCase();
  if (type.includes("pdf")) {
    return "PDF";
  }
  if (type.includes("wordprocessingml") || type.includes("msword")) {
    return "DOCX";
  }
  if (type.includes("markdown")) {
    return "Markdown";
  }
  if (type.includes("plain")) {
    return "Text";
  }
  const extension = document.originalFilename.split(".").pop();
  return extension ? extension.toUpperCase() : null;
}

function notReadyMessage(status: DocumentResponse["status"]): string {
  switch (status) {
    case "UPLOADING":
      return "This document is still uploading.";
    case "PROCESSING":
      return "This document is still processing.";
    case "FAILED":
      return "This document failed to process and cannot be used for questions.";
    default:
      return "This document is not ready for questions yet.";
  }
}
