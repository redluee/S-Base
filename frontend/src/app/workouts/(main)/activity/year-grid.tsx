"use client";

import { type KeyboardEvent, useEffect, useRef } from "react";
import { formatDay } from "@/components/sports/days";
import type { DayKind } from "@/components/sports/day-mark";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { CELL, CELL_BOX, CellCentre } from "./day-cell";

const STEPS: Record<string, number> = { ArrowUp: -1, ArrowDown: 1, ArrowLeft: -7, ArrowRight: 7 };
const WEEKDAY_LABELS = ["2024-01-01", null, "2024-01-03", null, "2024-01-05", null, null];

/** A column per week, a square per day, newest on the right. */
export function YearGrid({ columns, selected, today, kindOf, describe, onSelect }: {
  columns: (string | null)[][];
  selected: string;
  today: string;
  kindOf: (date: string) => DayKind;
  describe: (date: string) => string;
  onSelect: (date: string) => void;
}) {
  const scroller = useRef<HTMLDivElement>(null);
  const dates = columns.flat().filter((date): date is string => date !== null);
  const focusable = dates.includes(selected) ? selected : dates.at(-1);
  const first = dates[0];

  useEffect(() => {
    const element = scroller.current;
    if (element) element.scrollLeft = element.scrollWidth;
  }, [first]);

  const onKeyDown = (event: KeyboardEvent<HTMLButtonElement>, date: string) => {
    const step = STEPS[event.key];
    if (step === undefined) return;
    event.preventDefault();
    const next = dates[dates.indexOf(date) + step];
    if (!next) return;
    onSelect(next);
    scroller.current?.querySelector<HTMLButtonElement>(`[data-date="${next}"]`)?.focus();
  };

  return (
    <div className="flex gap-2">
      <div aria-hidden="true" className="flex shrink-0 flex-col gap-[3px] pt-5 text-[10px] text-muted-foreground">
        {WEEKDAY_LABELS.map((day, index) => (
          <span key={index} className="flex h-5 items-center sm:h-3">{day && formatDay(day, { weekday: "short" })}</span>
        ))}
      </div>
      <div ref={scroller} className="min-w-0 flex-1 overflow-x-auto pb-1 max-sm:[mask-image:linear-gradient(to_right,transparent,black_1.5rem)] max-sm:[scrollbar-width:none]">
        <div role="group" aria-label={t("workout.activity.calendar")} className="flex w-max gap-[3px] p-0.5 max-sm:pl-6">
          {columns.map((week, index) => {
            const month = week.find((date) => date?.endsWith("-01")) ?? (index === 0 ? week.find(Boolean) : undefined);
            const crowded = index === 0 && columns[1]?.some((date) => date?.endsWith("-01"));
            return (
              <div key={index} className="flex w-5 flex-col gap-[3px] sm:w-3">
                <span aria-hidden="true" className="h-4 whitespace-nowrap text-[10px] leading-4 text-muted-foreground">
                  {month && !crowded && index < columns.length - 1 && formatDay(month, { month: "short" })}
                </span>
                {week.map((date, row) => {
                  if (!date) return <span key={row} className="size-5 sm:size-3" />;
                  const kind = kindOf(date);
                  return (
                    <button
                      key={date}
                      type="button"
                      data-date={date}
                      tabIndex={date === focusable ? 0 : -1}
                      aria-pressed={date === selected}
                      aria-label={describe(date)}
                      title={describe(date)}
                      onClick={() => onSelect(date)}
                      onKeyDown={(event) => onKeyDown(event, date)}
                      className={cn(
                        CELL_BOX,
                        CELL[kind],
                        "cursor-pointer outline-none focus-visible:ring-2 focus-visible:ring-white",
                        date === today && "outline-1 outline-offset-1 outline-white/60 outline-solid",
                        date === selected && "ring-2 ring-white",
                      )}
                    >
                      <CellCentre kind={kind} />
                    </button>
                  );
                })}
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
}
