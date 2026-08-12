import type { ReactNode } from "react";
import { AppHeader } from "./AppHeader";

interface AppShellProps {
  sidebar: ReactNode;
  children: ReactNode;
}

export function AppShell({ sidebar, children }: AppShellProps) {
  return (
    <div className="flex h-screen flex-col overflow-hidden bg-slate-50">
      <AppHeader />
      <div className="flex flex-1 flex-col overflow-hidden md:flex-row">
        <aside className="flex max-h-72 w-full shrink-0 flex-col overflow-y-auto border-b border-slate-200 bg-white md:h-full md:max-h-none md:w-80 md:border-b-0 md:border-r">
          {sidebar}
        </aside>
        <main className="min-w-0 flex-1 overflow-y-auto">{children}</main>
      </div>
    </div>
  );
}
