const DAY_MS = 86_400_000;

const noon = (date: string) => Date.parse(`${date}T12:00:00Z`);

export function addDays(date: string, count: number): string {
  return new Date(noon(date) + count * DAY_MS).toISOString().slice(0, 10);
}

/** Monday of the week the date falls in. */
export function weekStart(date: string): string {
  return addDays(date, -((new Date(noon(date)).getUTCDay() + 6) % 7));
}

/** Calendar days ending on `end`, oldest first. */
export function lastDays(end: string, count: number): string[] {
  return Array.from({ length: count }, (_, index) => addDays(end, index - count + 1));
}

export function formatDay(date: string, options: Intl.DateTimeFormatOptions): string {
  return new Date(noon(date)).toLocaleDateString("nl-NL", { ...options, timeZone: "UTC" });
}
