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
      <span className="mb-4 flex size-12 items-center justify-center rounded-xl bg-secondary text-muted-foreground" aria-hidden="true">
        <Icon className="size-6" />
      </span>
      <h2 className="text-base font-medium text-foreground">{title}</h2>
      {text && <p className="mt-1 max-w-sm text-sm text-pretty text-muted-foreground">{text}</p>}
      {children && <div className="mt-5 flex flex-wrap justify-center gap-2">{children}</div>}
    </div>
  );
}
