/**
 * In-memory state that outlives a screen: the movies page unmounts while a detail page is open, and Back mounts it
 * again. Screens read what they showed last time so the first frame after Back already has every loaded page, and the
 * shell puts the scroll position back. Lives for the browser tab only (module scope), nothing is persisted.
 */
const values = new Map<string, unknown>();

export function recall<T>(key: string): T | undefined {
  return values.get(key) as T | undefined;
}

export function remember(key: string, value: unknown): void {
  values.set(key, value);
}

/** Keeps `current` when `next` has the same content, so a refetch that changed nothing keeps object identity. */
export function sameOrNext<T>(current: T | null | undefined, next: T): T {
  if (current === null || current === undefined) return next;
  return JSON.stringify(current) === JSON.stringify(next) ? current : next;
}

export interface ScrollMark {
  tab: string;
  y: number;
}

/** The mark only applies when the screen mounts again for the same tab soon after a Back/Forward navigation. */
export function shouldRestore(mark: ScrollMark | null, tab: string, poppedAt: number, now: number, windowMs = 3000) {
  return mark !== null && mark.tab === tab && mark.y > 0 && now - poppedAt <= windowMs;
}

let scrollMark: ScrollMark | null = null;
let poppedAt = Number.NEGATIVE_INFINITY;

if (typeof window !== "undefined") {
  window.addEventListener("popstate", () => {
    poppedAt = Date.now();
  });
}

/** Call when leaving the screen for a detail page. */
export function markScroll(tab: string, y: number): void {
  scrollMark = { tab, y };
}

/** Returns the position to restore for `tab`, or null. Call `clearScroll` once restoring is done. */
export function pendingScroll(tab: string): number | null {
  return shouldRestore(scrollMark, tab, poppedAt, Date.now()) && scrollMark ? scrollMark.y : null;
}

export function clearScroll(): void {
  scrollMark = null;
}
