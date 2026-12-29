import type { MinorSprint } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";

const COLOURS = {
  planned: "bg-zinc-800 text-zinc-300 border-white/5",
  active: "bg-brand/10 text-brand border-brand/20",
  completed: "bg-zinc-800 text-zinc-400 border-white/5",
} satisfies Record<MinorSprint["status"], string>;

export function SprintStatusBadge({ status }: { status: MinorSprint["status"] }) {
  return (
    <span className={cn("shrink-0 rounded border px-2.5 py-0.5 text-[10px] font-semibold uppercase", COLOURS[status])}>
      {t(`minor.sprintStatus.${status}`)}
    </span>
  );
}
