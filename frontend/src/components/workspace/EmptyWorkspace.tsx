import { ChatBubbleIcon } from "../icons";

export function EmptyWorkspace() {
  return (
    <div className="flex h-full flex-col items-center justify-center px-6 text-center">
      <div className="flex h-14 w-14 items-center justify-center rounded-2xl bg-slate-100">
        <ChatBubbleIcon className="h-7 w-7 text-slate-400" />
      </div>
      <p className="mt-4 text-base font-medium text-slate-700">No document selected</p>
      <p className="mt-1 max-w-sm text-sm text-slate-500">Select a document to start asking questions.</p>
    </div>
  );
}
