import type { TimelineDay } from "./timeline-helpers";

export const WINDOW_DAYS = 14;
export const WINDOW_ROWS = 150;

function chunkStart(days: readonly TimelineDay[], end: number, minDays: number, minRows: number): number {
  let rows = 0;
  let index = end;
  while (index > 0) {
    index -= 1;
    rows += days[index]?.rows.length ?? 0;
    if (end - index >= minDays && rows >= minRows) break;
  }
  return index;
}

function indexOfDay(days: readonly TimelineDay[], oldest: string): number {
  const index = days.findIndex((d) => d.day >= oldest);
  return index < 0 ? days.length : index;
}

export function initialOldest(days: readonly TimelineDay[], minDays = WINDOW_DAYS, minRows = WINDOW_ROWS): string | null {
  if (days.length === 0) return null;
  return days[chunkStart(days, days.length, minDays, minRows)]?.day ?? null;
}

export function olderOldest(
  days: readonly TimelineDay[],
  oldest: string,
  minDays = WINDOW_DAYS,
  minRows = WINDOW_ROWS,
): string {
  const end = indexOfDay(days, oldest);
  if (end === 0) return oldest;
  return days[chunkStart(days, end, minDays, minRows)]?.day ?? oldest;
}

export function visibleDays(days: readonly TimelineDay[], oldest: string | null): readonly TimelineDay[] {
  if (oldest === null) return days;
  return days.slice(indexOfDay(days, oldest));
}

export function hasOlder(days: readonly TimelineDay[], oldest: string | null): boolean {
  return oldest !== null && days.length > 0 && (days[0]?.day ?? oldest) < oldest;
}
