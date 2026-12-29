import type { ComponentType, ReactNode } from "react";

/** A page without records says what belongs there; a search without a match says how to get back. */
export function EmptyState({ icon: Icon, title, text, children }: {
  icon: ComponentType<{ className?: string }>;
  title: string;
  text?: string;
  children?: ReactNode;
}) {
  return (
    <div className="flex flex-col items-center px-4 py-12 text-center">
      <span className="mb-5 flex size-16 items-center justify-center rounded-full border-2 border-fin-line text-fin-muted" aria-hidden="true">
        <Icon className="size-6" />
      </span>
      <h2 className="font-fin-display text-fin-stat text-fin-strong">{title}</h2>
      {text && <p className="mt-1 max-w-sm text-fin-body text-pretty text-fin-subtle">{text}</p>}
      {children && <div className="mt-5 flex flex-wrap justify-center gap-2">{children}</div>}
    </div>
  );
}
