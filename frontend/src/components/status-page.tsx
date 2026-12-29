import type { ReactNode } from "react";

/** A page with only a message, for when the asked page cannot be shown. */
export function StatusPage({ title, children, actions }: { title: string; children: ReactNode; actions: ReactNode }) {
  return (
    <main id="main-content" className="flex min-h-dvh flex-1 flex-col items-center justify-center gap-6 px-6 py-12 text-center">
      <div className="max-w-md space-y-3">
        <h1 className="font-display text-2xl tracking-tight text-balance text-foreground sm:text-3xl">{title}</h1>
        <div className="space-y-2 text-sm text-pretty text-muted-foreground">{children}</div>
      </div>
      <div className="flex flex-wrap items-center justify-center gap-2">{actions}</div>
    </main>
  );
}

export const STATUS_ACTION = "h-11 bg-brand px-5 font-medium text-zinc-900 hover:bg-brand-hover";
