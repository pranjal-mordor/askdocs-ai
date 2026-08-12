import { forwardRef, type KeyboardEvent } from "react";

interface QuestionComposerProps {
  value: string;
  onChange: (value: string) => void;
  onSubmit: () => void;
  disabled: boolean;
}

export const QuestionComposer = forwardRef<HTMLTextAreaElement, QuestionComposerProps>(function QuestionComposer(
  { value, onChange, onSubmit, disabled },
  ref,
) {
  const canSubmit = !disabled && value.trim().length > 0;

  function handleKeyDown(event: KeyboardEvent<HTMLTextAreaElement>) {
    if (event.key === "Enter" && (event.ctrlKey || event.metaKey)) {
      event.preventDefault();
      if (canSubmit) {
        onSubmit();
      }
    }
  }

  return (
    <div className="shrink-0 border-t border-slate-200 bg-white p-4">
      <label htmlFor="chat-question" className="sr-only">
        Ask a question about this document
      </label>
      <div
        className={`flex items-end gap-2 rounded-xl border bg-white p-2 pl-3.5 shadow-sm transition ${
          disabled ? "border-slate-200 bg-slate-50" : "border-slate-300 focus-within:border-slate-400 focus-within:ring-2 focus-within:ring-slate-900/5"
        }`}
      >
        <textarea
          id="chat-question"
          ref={ref}
          value={value}
          onChange={(event) => onChange(event.target.value)}
          onKeyDown={handleKeyDown}
          disabled={disabled}
          rows={2}
          placeholder="Ask a question about this document..."
          className="max-h-40 flex-1 resize-none border-0 bg-transparent py-1.5 text-sm text-slate-800 placeholder:text-slate-400 focus:outline-none disabled:text-slate-400"
        />
        <button
          type="button"
          onClick={onSubmit}
          disabled={!canSubmit}
          className="shrink-0 rounded-lg bg-slate-900 px-4 py-2 text-sm font-medium text-white shadow-sm transition hover:bg-slate-800 active:bg-slate-950 disabled:cursor-not-allowed disabled:bg-slate-300 disabled:shadow-none"
        >
          Ask
        </button>
      </div>
      <p className="mt-1.5 pl-1 text-xs text-slate-500">Press Ctrl+Enter (or Cmd+Enter) to submit.</p>
    </div>
  );
});
