import * as React from "react";
import { cn } from "@/lib/utils";

function InlineAlert({
  children,
  className,
}: {
  children?: React.ReactNode;
  className?: string;
}) {
  if (!children) return null;
  return (
    <p
      role="alert"
      className={cn(
        "rounded-lg bg-destructive/10 ring-1 ring-destructive/20 px-3 py-2 text-sm text-destructive break-words",
        className
      )}
    >
      {children}
    </p>
  );
}

/** The message of a failed action on a page. Stays in view when the page is scrolled down. */
function PageAlert({ children, className }: { children?: React.ReactNode; className?: string }) {
  if (!children) return null;
  return (
    <div className={cn("sticky top-20 z-30 rounded-lg bg-background shadow-lg", className)}>
      <InlineAlert>{children}</InlineAlert>
    </div>
  );
}

export { InlineAlert, PageAlert };
