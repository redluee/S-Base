const pad = (value: number) => String(value).padStart(2, "0");

export function formatClock(seconds: number | null | undefined): string {
  if (seconds == null || Number.isNaN(seconds)) return "";
  const sign = seconds < 0 ? "-" : "";
  const abs = Math.abs(seconds);
  const hours = Math.floor(abs / 3600);
  const minutes = Math.floor((abs % 3600) / 60);
  return hours > 0 ? `${sign}${hours}:${pad(minutes)}:${pad(abs % 60)}` : `${sign}${minutes}:${pad(abs % 60)}`;
}

export function formatClockInput(seconds: number | null | undefined): string {
  if (seconds == null) return "";
  return seconds >= 3600 ? formatClock(seconds) : `${pad(Math.floor(seconds / 60))}:${pad(seconds % 60)}`;
}

export function parseClock(value: string): number | null {
  if (!value?.trim()) return null;
  if (value.includes(":")) {
    return value.split(":").reduce((total, part) => total * 60 + (parseInt(part, 10) || 0), 0);
  }
  const parsed = parseInt(value, 10);
  return Number.isNaN(parsed) ? null : parsed;
}

export function formatMinutesSeconds(totalSeconds: number): string {
  const min = Math.floor(totalSeconds / 60);
  const sec = totalSeconds % 60;
  if (min === 0) return `${sec}s`;
  return sec > 0 ? `${min}m ${sec}s` : `${min}m`;
}

/** The first digits typed into a field that was just opened replace its time instead of extending it. */
export function typeClock(raw: string, shown: string, justOpened: boolean): string {
  const typed = justOpened && raw.length > shown.length && raw.startsWith(shown) ? raw.slice(shown.length) : raw;
  return shiftClockDigits(typed);
}

export function shiftClockDigits(raw: string): string {
  const digits = raw.replace(/\D/g, "").replace(/^0+/, "").slice(-6).padStart(4, "0");
  const hours = digits.slice(0, -4);
  return `${hours ? `${hours}:` : ""}${digits.slice(-4, -2)}:${digits.slice(-2)}`;
}
