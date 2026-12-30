import { today } from "@backend/shared/dates";
import type { DashboardWorkout } from "@backend/types/dashboard";
import { DayMark } from "@/components/sports/day-mark";
import { dayKind } from "./week-logic";

/** Monday to Sunday. */
export function WeekDots({ workout }: { workout: DashboardWorkout }) {
  const now = today();
  return (
    <span className="flex shrink-0 items-center gap-1">
      {workout.week.map((day) => (
        <DayMark key={day.date} kind={dayKind(day, workout.sports)} isToday={day.date === now} />
      ))}
    </span>
  );
}
