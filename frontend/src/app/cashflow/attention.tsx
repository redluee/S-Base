import { ChevronRight, CircleAlert } from "lucide-react";
import Link from "next/link";
import type { ReactNode } from "react";
import { cn } from "@/lib/utils";
import { FOCUS, PRESS } from "./styles";

const BAR =
  "flex min-h-12 w-full items-center gap-3 rounded-fin-tile px-4 py-2.5 text-left text-sm font-medium";
/** What went wrong already, and what is about to. */
const LEVELS = {
  now: { bar: "bg-fin-danger-bg text-fin-danger-fg", hover: "hover:bg-fin-danger-raised", icon: "text-fin-danger" },
  soon: { bar: "bg-fin-surface text-fin-fg", hover: "hover:bg-fin-raised", icon: "text-fin-acct-yellow" },
};

/** What has to be dealt with, in one line above everything else. With a link or an action it leads to where that is done. */
export function Attention({ children, level = "now", href, onOpen }: {
  children: ReactNode;
  level?: keyof typeof LEVELS;
  href?: string;
  onOpen?: () => void;
}) {
  const colours = LEVELS[level];
  const content = (
    <>
      <CircleAlert className={cn("size-5 shrink-0", colours.icon)} strokeWidth={2.2} aria-hidden="true" />
      <span className="min-w-0 flex-1 wrap-anywhere">{children}</span>
      {(href || onOpen) && <ChevronRight className={cn("size-4 shrink-0", colours.icon)} aria-hidden="true" />}
    </>
  );
  const press = cn(BAR, colours.bar, colours.hover, FOCUS, PRESS, "cursor-pointer");
  if (href) {
    return (
      <Link href={href} className={press}>
        {content}
      </Link>
    );
  }
  if (onOpen) {
    return (
      <button type="button" onClick={onOpen} className={press}>
        {content}
      </button>
    );
  }
  return (
    <div role="status" className={cn(BAR, colours.bar)}>
      {content}
    </div>
  );
}
