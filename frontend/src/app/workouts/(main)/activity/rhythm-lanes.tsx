import type { ReactNode } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import type { ActivityFilter } from "./activity-logic";

export interface Lane {
  filter: Exclude<ActivityFilter, "all">;
  name: string;
  icon: ReactNode;
  weeks: number[];
  total: number;
}

const FULL_WEEK = 4;

/** One strip per activity with a bar per week, so it shows when each sport was in season. A tap filters the calendar. */
export function RhythmLanes({ lanes, filter, onFilter }: {
  lanes: Lane[];
  filter: ActivityFilter;
  onFilter: (next: ActivityFilter) => void;
}) {
  return (
    <ul className="flex flex-col gap-1">
      {lanes.map((lane) => {
        const on = filter === lane.filter;
        return (
          <li key={lane.filter}>
            <button
              type="button"
              aria-pressed={on}
              onClick={() => onFilter(on ? "all" : lane.filter)}
              className={cn(
                "grid min-h-14 w-full cursor-pointer grid-cols-[minmax(0,1fr)_auto] items-center gap-x-4 gap-y-1 rounded-2xl px-3 py-2 text-left outline-none transition-[background-color,opacity] focus-visible:ring-2 focus-visible:ring-white sm:grid-cols-[10rem_minmax(0,1fr)_5rem]",
                on ? "bg-white/10" : "hover:bg-white/[0.05]",
                filter !== "all" && !on && "opacity-50",
              )}
            >
              <span className="flex min-w-0 items-center gap-2.5 text-sm font-medium">
                <span className="shrink-0 text-(--module-color)">{lane.icon}</span>
                <span className="truncate">{lane.name}</span>
              </span>
              <span className="text-right text-sm text-muted-foreground tabular-nums sm:order-last">
                {t(lane.total === 1 ? "workout.activity.day" : "workout.activity.days", { count: String(lane.total) })}
              </span>
              <span aria-hidden="true" className="col-span-2 flex h-6 items-end gap-px sm:col-span-1">
                {lane.weeks.map((count, index) => (
                  <span
                    key={index}
                    className={cn("min-w-0 flex-1 rounded-[1px]", count ? (on ? "bg-(--module-color)" : "bg-(--module-color)/60") : "h-0.5 bg-white/10")}
                    style={count ? { height: `${(Math.min(count, FULL_WEEK) / FULL_WEEK) * 100}%` } : undefined}
                  />
                ))}
              </span>
            </button>
          </li>
        );
      })}
    </ul>
  );
}
