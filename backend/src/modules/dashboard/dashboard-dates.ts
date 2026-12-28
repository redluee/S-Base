import { WEEKDAY_SCHEDULES, weekdayOf } from "../../shared/lists";

export function addDays(day: string, days: number): string {
  const date = new Date(`${day}T12:00:00Z`);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}

export function startOfWeek(day: string): string {
  return addDays(day, -WEEKDAY_SCHEDULES.indexOf(weekdayOf(day)));
}

export function lastMonths(day: string, count: number): string[] {
  const [year, month] = day.split("-").map(Number);
  return Array.from({ length: count }, (_, index) =>
    new Date(Date.UTC(year, month - count + index, 1)).toISOString().slice(0, 7),
  );
}
