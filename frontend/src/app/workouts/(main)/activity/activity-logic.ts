import type { ActivityHistory } from "@backend/types/workout";
import type { DayKind } from "@/components/sports/day-mark";
import { addDays, weekStart } from "@/components/sports/days";

export type ActivityFilter = "all" | "workout" | number;
export type ActivityRange = "recent" | number;

export interface ActivityDay {
  workouts: ActivityHistory["workouts"];
  sportIds: number[];
}

export function groupByDay({ workouts, sportDays }: Pick<ActivityHistory, "workouts" | "sportDays">) {
  const days = new Map<string, ActivityDay>();
  const day = (date: string) => {
    let found = days.get(date);
    if (!found) {
      found = { workouts: [], sportIds: [] };
      days.set(date, found);
    }
    return found;
  };
  for (const workout of workouts) day(workout.date).workouts.push(workout);
  for (const entry of sportDays) day(entry.date).sportIds.push(entry.sportId);
  return days;
}

export function dayKindFor(day: ActivityDay | undefined, filter: ActivityFilter): DayKind {
  if (!day) return "rest";
  const workout = day.workouts.length > 0 && (filter === "all" || filter === "workout");
  const sport = filter === "all" ? day.sportIds.length > 0 : typeof filter === "number" && day.sportIds.includes(filter);
  if (workout) return sport ? "both" : "workout";
  return sport ? "sport" : "rest";
}

/** Columns of seven dates from Monday; `null` marks a day outside the range or in the future. */
export function weekColumns(range: ActivityRange, today: string): (string | null)[][] {
  const end = range === "recent" || `${range}-12-31` > today ? today : `${range}-12-31`;
  const start = range === "recent" ? addDays(weekStart(today), -52 * 7) : `${range}-01-01`;
  const columns: (string | null)[][] = [];
  for (let monday = weekStart(start); monday <= end; monday = addDays(monday, 7)) {
    columns.push(
      Array.from({ length: 7 }, (_, index) => {
        const date = addDays(monday, index);
        return date >= start && date <= end ? date : null;
      }),
    );
  }
  return columns;
}

export function yearsWithActivity(days: Map<string, ActivityDay>, today: string): number[] {
  const years = new Set([...days.keys()].map((date) => Number(date.slice(0, 4))));
  years.add(Number(today.slice(0, 4)));
  return [...years].sort((a, b) => b - a);
}

/** Weeks in a row with at least one activity. A week that has only just started does not break the current run. */
export function weekStreaks(days: Map<string, ActivityDay>, filter: ActivityFilter, today: string) {
  const active = new Set<string>();
  for (const [date, day] of days) if (dayKindFor(day, filter) !== "rest") active.add(weekStart(date));
  let longest = 0;
  let run = 0;
  let previous = "";
  for (const week of [...active].sort()) {
    run = previous && addDays(previous, 7) === week ? run + 1 : 1;
    longest = Math.max(longest, run);
    previous = week;
  }
  let current = 0;
  let week = weekStart(today);
  if (!active.has(week)) week = addDays(week, -7);
  for (; active.has(week); week = addDays(week, -7)) current++;
  return { current, longest };
}

/** How many days of each week in the range match the filter. */
export function weeklyCounts(columns: (string | null)[][], days: Map<string, ActivityDay>, filter: ActivityFilter) {
  return columns.map(
    (week) => week.filter((date) => date !== null && dayKindFor(days.get(date), filter) !== "rest").length,
  );
}
