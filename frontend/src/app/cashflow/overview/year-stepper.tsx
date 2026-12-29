"use client";

import { ChevronLeft, ChevronRight } from "lucide-react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { FOCUS } from "../styles";

const ARROW = cn(
  "flex size-11 cursor-pointer items-center justify-center rounded-full text-fin-subtle transition-colors hover:text-fin-fg disabled:cursor-default disabled:text-fin-ring",
  FOCUS,
);

/** One year at a time with the arrows, or straight to a year from the list in the middle. */
export function YearStepper({ year, first, last, onChange }: {
  year: number;
  first: number;
  last: number;
  onChange: (year: number) => void;
}) {
  const years = Array.from({ length: last - first + 1 }, (_, index) => last - index);
  return (
    <div className="-mr-1 flex shrink-0 items-center">
      <button type="button" aria-label={t("Previous year")} disabled={year <= first} onClick={() => onChange(year - 1)} className={ARROW}>
        <ChevronLeft className="size-[18px]" aria-hidden="true" />
      </button>
      <select
        aria-label={t("Jaar")}
        value={year}
        onChange={(event) => onChange(Number(event.target.value))}
        className={cn(
          "h-11 cursor-pointer appearance-none rounded-full bg-transparent px-1 text-center font-fin-display text-fin-step text-fin-fg tabular-nums [&>option]:bg-fin-raised",
          FOCUS,
        )}
      >
        {years.map((value) => (
          <option key={value} value={value}>
            {value}
          </option>
        ))}
      </select>
      <button type="button" aria-label={t("Next year")} disabled={year >= last} onClick={() => onChange(year + 1)} className={ARROW}>
        <ChevronRight className="size-[18px]" aria-hidden="true" />
      </button>
    </div>
  );
}
