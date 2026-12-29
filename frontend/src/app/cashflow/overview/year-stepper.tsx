"use client";

import { ChevronLeft, ChevronRight } from "lucide-react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { FOCUS } from "../styles";

/** One year at a time with the arrows, or straight to a year from the list in the middle. */
export function YearStepper({ year, first, last, onChange }: {
  year: number;
  first: number;
  last: number;
  onChange: (year: number) => void;
}) {
  const years = Array.from({ length: last - first + 1 }, (_, index) => last - index);
  const arrow = cn(
    "flex size-9 cursor-pointer items-center justify-center rounded-lg text-muted-foreground transition-colors hover:bg-secondary hover:text-foreground disabled:cursor-default disabled:opacity-40 disabled:hover:bg-transparent max-sm:size-11 pointer-coarse:size-11",
    FOCUS,
  );
  return (
    <div className="flex items-center rounded-lg ring-1 ring-border">
      <button type="button" aria-label={t("Previous year")} disabled={year <= first} onClick={() => onChange(year - 1)} className={arrow}>
        <ChevronLeft className="size-4" aria-hidden="true" />
      </button>
      <select
        aria-label={t("Jaar")}
        value={year}
        onChange={(event) => onChange(Number(event.target.value))}
        className={cn(
          "h-9 cursor-pointer appearance-none rounded-lg bg-transparent px-2 text-center text-base font-semibold text-foreground tabular-nums max-sm:h-11 pointer-coarse:h-11 [&>option]:bg-popover",
          FOCUS,
        )}
      >
        {years.map((value) => (
          <option key={value} value={value}>
            {value}
          </option>
        ))}
      </select>
      <button type="button" aria-label={t("Next year")} disabled={year >= last} onClick={() => onChange(year + 1)} className={arrow}>
        <ChevronRight className="size-4" aria-hidden="true" />
      </button>
    </div>
  );
}
