import type { ChatMessage as ChatMessageModel } from "../../hooks/useChat";
import { CitationList } from "./CitationList";

interface ChatMessageProps {
  message: ChatMessageModel;
}

export function ChatMessage({ message }: ChatMessageProps) {
  return (
    <div className="space-y-3">
      <div className="flex justify-end">
        <div className="max-w-2xl whitespace-pre-wrap break-words rounded-2xl bg-slate-900 px-4 py-2.5 text-sm leading-relaxed text-white shadow-sm">
          <span className="sr-only">You: </span>
          {message.question}
        </div>
      </div>

      <div className="flex max-w-2xl items-start gap-2.5">
        <div
          className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-slate-900 text-[11px] font-semibold text-white"
          aria-hidden="true"
        >
          A
        </div>
        <div className="min-w-0 flex-1 rounded-2xl border border-slate-200 bg-white px-4 py-3 text-sm text-slate-800 shadow-sm">
          <span className="sr-only">Answer: </span>
          {message.status === "pending" ? (
            <p className="flex items-center gap-2 text-slate-500">
              <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-slate-400" aria-hidden="true" />
              Thinking…
            </p>
          ) : message.status === "error" ? (
            <p className="text-red-600">{message.errorMessage}</p>
          ) : (
            <>
              <p className="whitespace-pre-wrap break-words leading-relaxed">
                {stripSourceMarkers(message.answer ?? "")}
              </p>
              <CitationList citations={message.citations} />
            </>
          )}
        </div>
      </div>
    </div>
  );
}

/**
 * The prompt asks the model to cite "[Source N]" inline for grounding purposes, but that's an
 * internal RAG artifact - the structured Sources section (from response.citations) is the only
 * user-facing citation display. This only affects presentation; message.answer itself is untouched.
 */
const SOURCE_MARKER_PATTERN = /\s?\[Source\s*\d+\]/gi;

function stripSourceMarkers(answer: string): string {
  return answer.replace(SOURCE_MARKER_PATTERN, "").trim();
}
