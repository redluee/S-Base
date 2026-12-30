import type { DashboardWorkout } from "@backend/types/dashboard";
import type { DayKind } from "@/components/sports/day-mark";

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
