const PATTERNS = [
  /(?:^|[^0-9])((?:19|20)\d\d)(\d\d)(\d\d)[_-](\d\d)(\d\d)(\d\d)/,
  /(?:^|[^0-9])((?:19|20)\d\d)-(\d\d)-(\d\d)(?:[ _T-]| at )(\d\d)[.:-](\d\d)[.:-](\d\d)/,
  /^(?:IMG|VID)-((?:19|20)\d\d)(\d\d)(\d\d)-WA\d+/i,
];

const two = (value: number) => String(value).padStart(2, "0");

export function localDateTime(date: Date): string {
  const day = `${date.getFullYear()}-${two(date.getMonth() + 1)}-${two(date.getDate())}`;
  return `${day}T${two(date.getHours())}:${two(date.getMinutes())}:${two(date.getSeconds())}`;
}

export function isWallClock(value: string): boolean {
  const parsed = new Date(`${value}Z`);
  return !Number.isNaN(parsed.getTime()) && parsed.toISOString().slice(0, 19) === value;
}

export function takenAtFromName(name: string): string | null {
  for (const pattern of PATTERNS) {
    const match = pattern.exec(name);
    if (!match) continue;
    const [, year, month, day, hour = "12", minute = "00", second = "00"] = match;
    const value = `${year}-${month}-${day}T${hour}:${minute}:${second}`;
    if (isWallClock(value)) return value;
  }
  return null;
}

export function within(takenAt: string, period: { startAt: string; endAt: string }): string {
  if (takenAt < period.startAt) return period.startAt;
  return takenAt > period.endAt ? period.endAt : takenAt;
}
