const zone = { timeZone: "UTC" } as const;

export function parseLocal(value: string): Date {
  return new Date(`${value.slice(0, 19)}${value.length <= 10 ? "T00:00:00" : ""}Z`);
}

const formatter = (options: Intl.DateTimeFormatOptions) => new Intl.DateTimeFormat("nl-NL", { ...zone, ...options });

const shortFormat = formatter({ weekday: "short", day: "numeric", month: "short", year: "numeric" });
const longFormat = formatter({ day: "numeric", month: "long", year: "numeric" });
const dayMonthFormat = formatter({ day: "numeric", month: "long" });
const monthFormat = formatter({ month: "long", year: "numeric" });

export const formatShortDay = (value: string) => shortFormat.format(parseLocal(value)).replace(/\./g, "");
export const formatLongDay = (value: string) => longFormat.format(parseLocal(value));
export const formatDayMonth = (value: string) => dayMonthFormat.format(parseLocal(value));
export const formatMonth = (month: string) => monthFormat.format(parseLocal(`${month.slice(0, 7)}-01`));
export const formatTime = (value: string) => value.slice(11, 16);

export function formatRange(startAt: string, endAt: string): string {
  const [start, end] = startAt <= endAt ? [startAt, endAt] : [endAt, startAt];
  if (start.slice(0, 10) === end.slice(0, 10)) return formatShortDay(start);
  if (start.slice(0, 7) === end.slice(0, 7)) return `${Number(start.slice(8, 10))} - ${formatLongDay(end)}`;
  if (start.slice(0, 4) === end.slice(0, 4)) return `${formatDayMonth(start)} - ${formatLongDay(end)}`;
  return `${formatLongDay(start)} - ${formatLongDay(end)}`;
}

export function formatDuration(ms: number): string {
  const total = Math.max(0, Math.round(ms / 1000));
  const hours = Math.floor(total / 3600);
  const minutes = Math.floor((total % 3600) / 60);
  const seconds = String(total % 60).padStart(2, "0");
  return hours > 0 ? `${hours}:${String(minutes).padStart(2, "0")}:${seconds}` : `${minutes}:${seconds}`;
}

export function formatBytes(bytes: number): string {
  const units = ["B", "kB", "MB", "GB", "TB"];
  let value = bytes;
  let unit = 0;
  while (value >= 1000 && unit < units.length - 1) {
    value /= 1000;
    unit += 1;
  }
  return `${value.toLocaleString("nl-NL", { maximumFractionDigits: unit < 2 ? 0 : 1 })} ${units[unit]}`;
}

export function localDate(now: Date = new Date()): string {
  const pad = (part: number) => String(part).padStart(2, "0");
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}
