import Link from "next/link";
import { Play, Zap } from "lucide-react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";

export function QuickStartLink({ compact = false }: { compact?: boolean }) {
  return (
    <Link
      href="/workouts/session/quick"
      className={cn(
        "group flex items-center justify-between gap-4 rounded-full bg-card ring-1 ring-white/[0.06] transition-colors hover:bg-white/[0.09] outline-none focus-visible:ring-3 focus-visible:ring-ring/50",
        compact ? "pl-5 pr-2 py-2" : "pl-7 pr-3 py-3 min-h-[6.5rem]"
      )}
    >
      <span className="flex items-center gap-3">
        <Zap className={cn("shrink-0 text-brand fill-brand/20", compact ? "size-5" : "size-6")} aria-hidden="true" />
        <span className={cn("font-medium text-foreground", compact ? "text-base" : "text-xl")}>{t("Quick start")}</span>
      </span>
      <span
        className={cn(
          "shrink-0 rounded-full bg-brand text-zinc-950 inline-flex items-center justify-center transition-transform duration-200 ease-out group-hover:scale-105 group-active:scale-95",
          compact
            ? "size-11"
            : "size-20 shadow-[0_0_2.5rem_color-mix(in_oklab,var(--color-brand)_40%,transparent)]"
        )}
      >
        <Play className={cn("fill-current translate-x-0.5", compact ? "size-4" : "size-7")} aria-hidden="true" />
      </span>
    </Link>
  );
}
