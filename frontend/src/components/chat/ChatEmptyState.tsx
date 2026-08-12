import { ChatBubbleIcon } from "../icons";

const EXAMPLE_QUESTIONS = ["Summarize this document", "What are the key points?"];

interface ChatEmptyStateProps {
  onExampleSelected: (question: string) => void;
}

export function ChatEmptyState({ onExampleSelected }: ChatEmptyStateProps) {
  return (
    <div className="flex h-full flex-col items-center justify-center px-6 text-center">
      <div className="flex h-14 w-14 items-center justify-center rounded-2xl bg-white shadow-sm ring-1 ring-slate-200">
        <ChatBubbleIcon className="h-6 w-6 text-slate-400" />
      </div>
      <p className="mt-4 text-base font-medium text-slate-700">Ask anything about this document</p>
      <p className="mt-1 max-w-sm text-sm text-slate-500">
        Questions are answered using the contents of the selected document.
      </p>
      <div className="mt-5 flex flex-wrap justify-center gap-2">
        {EXAMPLE_QUESTIONS.map((question) => (
          <button
            key={question}
            type="button"
            onClick={() => onExampleSelected(question)}
            className="rounded-full border border-slate-200 bg-white px-3.5 py-1.5 text-xs font-medium text-slate-600 shadow-sm transition hover:border-slate-300 hover:text-slate-900"
          >
            {question}
          </button>
        ))}
      </div>
    </div>
  );
}
