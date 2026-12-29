import { ChevronRight } from "lucide-react";
import Link from "next/link";
import type { ReactNode } from "react";
import { cn } from "@/lib/utils";
import { FOCUS } from "./styles";

const BAR =
  "flex min-h-12 w-full items-center gap-3 rounded-fin-tile bg-fin-danger-bg px-4 py-2.5 text-left text-sm font-medium text-fin-danger-fg";

/** What has to be dealt with, in one line above everything else. With a link or an action it leads to where that is done. */
export function Attention({ children, href, onOpen }: { children: ReactNode; href?: string; onOpen?: () => void }) {
  const content = (
    <>
      <span aria-hidden="true" className="size-2 shrink-0 rounded-full bg-fin-danger" />
      <span className="min-w-0 flex-1 wrap-anywhere">{children}</span>
      {(href || onOpen) && <ChevronRight className="size-4 shrink-0 text-fin-danger" aria-hidden="true" />}
    </>
  );
  const press = cn(BAR, FOCUS, "cursor-pointer transition-colors hover:bg-fin-danger-raised");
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
    <div role="status" className={BAR}>
      {content}
    </div>
  );
}
