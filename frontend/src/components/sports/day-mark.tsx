import { cn } from "@/lib/utils";

export type DayKind = "rest" | "workout" | "sport" | "both";

/** A filled dot is a workout, a ring with a centre is a sport, both is a filled dot with a ring, rest is a speck. */
export function DayMark({ kind, isToday = false }: { kind: DayKind; isToday?: boolean }) {
  return (
    <span aria-hidden="true" className="flex size-3 items-center justify-center">
      {kind === "rest" ? (
        <span className={cn(isToday ? "size-2.5 rounded-full border border-white/50" : "size-1 rounded-full bg-white/25")} />
      ) : kind === "workout" ? (
        <span className="size-2.5 rounded-full bg-(--module-color)" />
      ) : (
        <span className="flex size-3 items-center justify-center rounded-full border-[1.5px] border-(--module-color)">
          <span className={cn("rounded-full bg-(--module-color)", kind === "both" ? "size-1.5" : "size-1")} />
        </span>
      )}
    </span>
  );
}
