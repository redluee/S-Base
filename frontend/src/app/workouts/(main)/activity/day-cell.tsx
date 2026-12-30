import type { DayKind } from "@/components/sports/day-mark";
import { cn } from "@/lib/utils";

/** Bright is a workout, dim is a sport, bright with a dark centre is both, so the kinds differ in lightness and not only in hue. */
export const CELL: Record<DayKind, string> = {
  rest: "bg-white/[0.07]",
  workout: "bg-(--module-color)",
  sport: "bg-(--module-color)/40",
  both: "bg-(--module-color)",
};

export function CellCentre({ kind }: { kind: DayKind }) {
  return kind === "both" ? <span className="size-2 rounded-full bg-black/75 sm:size-1.5" /> : null;
}

export const CELL_BOX = "flex size-5 items-center justify-center rounded-md sm:size-3 sm:rounded-[3px]";

export function LegendCell({ kind }: { kind: DayKind }) {
  return (
    <span aria-hidden="true" className={cn(CELL_BOX, CELL[kind])}>
      <CellCentre kind={kind} />
    </span>
  );
}
