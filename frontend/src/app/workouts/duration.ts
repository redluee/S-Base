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

/** What was typed or pasted into the shown text, wherever the cursor was. Null when text was removed or replaced. */
function insertedText(raw: string, shown: string): string | null {
  const length = raw.length - shown.length;
  if (length <= 0) return null;
  let start = 0;
  while (start < shown.length && raw[start] === shown[start]) start += 1;
  return raw.slice(start + length) === shown.slice(start) ? raw.slice(start, start + length) : null;
}

/** Typed digits always come at the end. The first ones in a field that was just opened replace its time. */
export function typeClock(raw: string, shown: string, justOpened: boolean): string {
  const typed = insertedText(raw, shown);
  if (typed === null) return shiftClockDigits(raw);
  return shiftClockDigits(justOpened ? typed : shown + typed);
}

export function shiftClockDigits(raw: string): string {
  const digits = raw.replace(/\D/g, "").replace(/^0+/, "").slice(-6).padStart(4, "0");
  const hours = digits.slice(0, -4);
  return `${hours ? `${hours}:` : ""}${digits.slice(-4, -2)}:${digits.slice(-2)}`;
}
