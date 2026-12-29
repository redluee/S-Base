import type { DashboardWorkout } from "@backend/types/dashboard";

/** Calendar days ending on `end`, oldest first. */
export function lastDays(end: string, count: number): string[] {
  const noon = Date.parse(`${end}T12:00:00Z`);
  return Array.from({ length: count }, (_, index) => new Date(noon - (count - 1 - index) * 86_400_000).toISOString().slice(0, 10));
}

export type DayKind = "rest" | "workout" | "sport" | "both";

export function dayKind(day: DashboardWorkout["week"][number], sports: DashboardWorkout["sports"]): DayKind {
  const sport = sports.some((entry) => entry.date === day.date);
  if (day.count > 0) return sport ? "both" : "workout";
  return sport ? "sport" : "rest";
}

export function weekTotals({ week, sports }: Pick<DashboardWorkout, "week" | "sports">) {
  const kinds = week.map((day) => dayKind(day, sports));
  return {
    workouts: kinds.filter((kind) => kind === "workout" || kind === "both").length,
    sports: kinds.filter((kind) => kind === "sport" || kind === "both").length,
  };
}
