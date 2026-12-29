import { ChevronRight } from "lucide-react";
import Link from "next/link";
import { cn } from "@/lib/utils";
import { GROUP, INSET_FOCUS } from "../styles";

export interface AttentionRow {
  key: string;
  /** What is wrong, one short sentence each. */
  texts: string[];
  /** What a press on it does about that. Without one it only says what is wrong. */
  action?: string;
  /** What is wrong already says what a press does, so on a phone it stays at that one line. */
  isClear?: boolean;
  href?: string;
  onOpen?: () => void;
  busy?: boolean;
}

const BAR = "flex min-h-12 w-full items-center gap-3 bg-fin-danger-bg px-4 py-3 text-left text-sm text-fin-danger-fg";
const PRESS = cn(BAR, "cursor-pointer transition-colors hover:bg-fin-danger-raised aria-busy:cursor-progress", INSET_FOCUS);

/** What has to be dealt with on an invoice: a line for each place where that is done, and a press leads there. */
export function AttentionRows({ rows }: { rows: AttentionRow[] }) {
  if (rows.length === 0) return null;
  return (
    <ul className={cn(GROUP, "rounded-fin-tile")}>
      {rows.map(({ key, texts, action, isClear, href, onOpen, busy }) => {
        const content = (
          <>
            <span aria-hidden="true" className="mt-1.5 size-2 shrink-0 self-start rounded-full bg-fin-danger" />
            <span className="flex min-w-0 flex-1 flex-wrap items-center justify-between gap-x-4 gap-y-0.5">
              <span className="min-w-0 font-medium wrap-anywhere">
                {texts.map((text) => (
                  <span key={text} className="block">
                    {text}
                  </span>
                ))}
              </span>{" "}
              {action && <span className={cn("font-semibold text-fin-danger", isClear && "max-sm:sr-only")}>{action}</span>}
            </span>
            {action && <ChevronRight className="size-4 shrink-0 text-fin-danger" aria-hidden="true" />}
          </>
        );
        return (
          <li key={key}>
            {href ? (
              <Link href={href} className={PRESS}>
                {content}
              </Link>
            ) : onOpen ? (
              <button type="button" onClick={onOpen} aria-busy={busy || undefined} className={PRESS}>
                {content}
              </button>
            ) : (
              <div className={BAR}>{content}</div>
            )}
          </li>
        );
      })}
    </ul>
  );
}
