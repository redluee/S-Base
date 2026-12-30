import type { DayKind } from "@/components/sports/day-mark";
import { cn } from "@/lib/utils";

/** Filled is a workout, an outline is a sport, an outline with a filled centre is both. */
export const CELL: Record<DayKind, string> = {
  rest: "bg-white/[0.07]",
  workout: "bg-(--module-color)",
  sport: "border-2 border-(--module-color)",
  both: "border-2 border-(--module-color)",
};

export function CellCentre({ kind }: { kind: DayKind }) {
  return kind === "both" ? <span className="size-1.5 rounded-[1px] bg-(--module-color) sm:size-1" /> : null;
}

export const CELL_BOX = "flex size-4 items-center justify-center rounded-[4px] sm:size-3 sm:rounded-[3px]";

export function LegendCell({ kind }: { kind: DayKind }) {
  return (
    <span aria-hidden="true" className={cn(CELL_BOX, CELL[kind])}>
      <CellCentre kind={kind} />
    </span>
  );
}
