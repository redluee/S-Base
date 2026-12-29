export const APP_TIME_ZONE = "Europe/Amsterdam";

const CALENDAR_DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

const calendarDateFormat = new Intl.DateTimeFormat("en-CA", {
  timeZone: APP_TIME_ZONE,
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
});

export function parseDateString(dateStr: string): Date {
  return new Date(dateStr.includes("T") ? dateStr : `${dateStr.replace(" ", "T")}Z`);
}

export function today(now: Date = new Date()): string {
  return calendarDateFormat.format(now);
}

export function startOfToday(now: Date = new Date()): number {
  const day = today(now);
  let start = Date.parse(`${day}T00:00:00Z`) - 3 * 3_600_000;
  while (today(new Date(start)) < day) start += 3_600_000;
  return start;
}

export function isCalendarDate(value: unknown): value is string {
  if (typeof value !== "string" || !CALENDAR_DATE_PATTERN.test(value)) return false;
  const parsed = new Date(`${value}T12:00:00Z`);
  return !Number.isNaN(parsed.getTime()) && parsed.toISOString().slice(0, 10) === value;
}

const DATE_WITH_TIME_PATTERN = /^(\d{4}-\d{2}-\d{2})[T ]\d{2}:\d{2}(?::\d{2}(?:\.\d+)?)?(Z|[+-]\d{2}:?\d{2})?$/;

export function calendarDateOf(value: string): string | null {
  const [, date = value, zone] = DATE_WITH_TIME_PATTERN.exec(value) ?? [];
  if (!isCalendarDate(date)) return null;
  const moment = new Date(value.replace(" ", "T"));
  return zone && !Number.isNaN(moment.getTime()) ? today(moment) : date;
}

export function daysBetween(from: string, to: string): number {
  return Math.round((Date.parse(`${to}T00:00:00Z`) - Date.parse(`${from}T00:00:00Z`)) / 86_400_000);
}
