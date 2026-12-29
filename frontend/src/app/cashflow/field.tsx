import type { ReactNode } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";

/** Labels the single control inside it. Put a second control next to the field, not in it. */
export function Field({
  label,
  optional = false,
  error,
  className,
  children,
}: {
  label: ReactNode;
  optional?: boolean;
  error?: string;
  className?: string;
  children: ReactNode;
}) {
  return (
    <div className={cn("space-y-1.5", className)}>
      <label className="block space-y-1.5">
        <span className="flex items-center gap-1 text-xs leading-none font-medium text-zinc-400">
          {label}
          {optional && <span className="font-normal text-zinc-500">({t("optioneel")})</span>}
        </span>
        {children}
      </label>
      {error && (
        <p role="alert" className="text-xs font-medium text-rose-400">
          {error}
        </p>
      )}
    </div>
  );
}
