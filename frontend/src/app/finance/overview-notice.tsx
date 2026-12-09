import type { ReactNode } from "react";
import { cx } from "./ui";

/** One compact line of context (incomplete data, history, scope) with a small leading dot. */
export function NoticeRow({ children, tone = "info" }: { children: ReactNode; tone?: "info" | "warn" }) {
  return (
    <p
      role={tone === "warn" ? "status" : undefined}
      className={cx(
        "m-0 flex items-start gap-2 text-fin-meta font-medium",
        tone === "warn" ? "text-fin-soft" : "text-fin-muted",
      )}
    >
      <span
        aria-hidden="true"
        className={cx(
          "mt-[7px] size-1.5 shrink-0 rounded-full",
          tone === "warn" ? "bg-fin-soft" : "bg-fin-ring",
        )}
      />
      <span className="min-w-0">{children}</span>
    </p>
  );
}
