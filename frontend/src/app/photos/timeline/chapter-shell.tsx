import type { ReactNode } from "react";
import { cn } from "@/lib/utils";

export function ChapterShell({
  date,
  note,
  dot = "bg-zinc-500",
  children,
}: {
  date: string;
  note?: string;
  dot?: string;
  children: ReactNode;
}) {
  return (
    <article className="relative pb-10 [content-visibility:auto] [contain-intrinsic-size:auto_480px] md:pb-14">
      <div className="mb-3 flex flex-wrap items-baseline gap-x-3 gap-y-1">
        <span aria-hidden="true" className={cn("size-2.5 shrink-0 self-center rounded-full", dot)} />
        <h2 className="text-[0.95rem] font-semibold text-white">{date}</h2>
        {note && <span className="text-sm text-zinc-400">{note}</span>}
      </div>
      {children}
    </article>
  );
}
