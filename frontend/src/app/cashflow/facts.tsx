import type { ReactNode } from "react";
import { cn } from "@/lib/utils";
import { GROUP, ROW_TONE } from "./styles";

export interface Fact {
  label: string;
  /** What is empty is left out. */
  value: ReactNode;
  danger?: boolean;
}

/** What is known about a record, one fact per line. */
export function Facts({ facts, className }: { facts: (Fact | false | null | undefined)[]; className?: string }) {
  const known = facts.filter((fact): fact is Fact => Boolean(fact && fact.value));
  if (known.length === 0) return null;
  return (
    <dl className={cn(GROUP, className)}>
      {known.map(({ label, value, danger }) => (
        <div key={label} className={cn("flex min-h-12 items-baseline justify-between gap-6 px-4 py-3 text-sm", ROW_TONE)}>
          <dt className="shrink-0 text-fin-muted">{label}</dt>
          <dd className={cn("min-w-0 text-right font-medium wrap-anywhere", danger ? "text-fin-danger" : "text-fin-fg")}>{value}</dd>
        </div>
      ))}
    </dl>
  );
}
