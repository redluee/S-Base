"use client";

import { ChevronLeft, ChevronRight } from "lucide-react";
import { type CSSProperties, useState } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { FOCUS, PRESS } from "../styles";

const ARROW = cn(
  "flex size-11 cursor-pointer items-center justify-center rounded-full text-fin-subtle hover:bg-fin-raised hover:text-fin-fg disabled:cursor-default disabled:bg-transparent disabled:text-fin-ring",
  PRESS,
  FOCUS,
);

function useDirection(year: number): number {
  const [shown, setShown] = useState({ year, direction: 0 });
  if (shown.year === year) return shown.direction;
  const direction = year > shown.year ? 1 : -1;
  setShown({ year, direction });
  return direction;
}

/** One year at a time with the arrows, or straight to a year from the list in the middle. */
export function YearStepper({ year, first, last, onChange }: {
  year: number;
  first: number;
  last: number;
  onChange: (year: number) => void;
}) {
  /** Which way the year moves in: the same way as the arrow that was pressed. */
  const direction = useDirection(year);
  const years = Array.from({ length: last - first + 1 }, (_, index) => last - index);
  return (
    <div className="flex shrink-0 items-center justify-between rounded-full bg-fin-surface">
      <button type="button" aria-label={t("Previous year")} disabled={year <= first} onClick={() => onChange(year - 1)} className={ARROW}>
        <ChevronLeft className="size-[18px]" aria-hidden="true" />
      </button>
      <select
        key={year}
        style={{ "--fin-dir": direction } as CSSProperties}
        aria-label={t("Jaar")}
        value={year}
        onChange={(event) => onChange(Number(event.target.value))}
        className={cn(
          "large-field h-11 animate-fin-swipe cursor-pointer appearance-none rounded-full bg-transparent px-1 text-center font-fin-display text-fin-step text-fin-fg tabular-nums [&>option]:bg-fin-raised",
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
