import { pageUserId } from "@/lib/api/page-user";

/**
 * State that outlives a screen: the movies page unmounts while a detail page is open, and Back mounts it again.
 * Screens read what they showed last time so the first frame after Back already has every loaded page, and the shell
 * puts the scroll position back. It lives in memory; opening a detail page also saves it in the session storage of the
 * tab, because iOS can drop the page and an update of the app loads it again.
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

export interface SavedScreen {
  userId: number;
  mark: ScrollMark;
  values: [string, unknown][];
}

const STORAGE_KEY = "movies-screen";

export const serializeScreen = (screen: SavedScreen): string => JSON.stringify(screen);

/** Null for anything broken and for what another user of this tab left behind. */
export function parseScreen(raw: string | null, userId: number | null): SavedScreen | null {
  if (!raw || userId === null) return null;
  try {
    const saved = JSON.parse(raw) as Partial<SavedScreen> | null;
    const valid = saved?.userId === userId && typeof saved.mark?.y === "number" && Array.isArray(saved.values);
    return valid ? (saved as SavedScreen) : null;
  } catch {
    return null;
  }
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
  const userId = pageUserId();
  if (userId === null) return;
  try {
    window.sessionStorage.setItem(STORAGE_KEY, serializeScreen({ userId, mark: scrollMark, values: [...values] }));
  } catch {
    forgetSaved();
  }
}

/** Returns the position to restore for `tab`, or null. Call `clearScroll` once restoring is done. */
export function pendingScroll(tab: string): number | null {
  return shouldRestore(scrollMark, tab, poppedAt, Date.now()) && scrollMark ? scrollMark.y : null;
}

export function clearScroll(): void {
  scrollMark = null;
  forgetSaved();
}

function forgetSaved(): void {
  try {
    window.sessionStorage.removeItem(STORAGE_KEY);
  } catch {}
}

/** Reads back what was saved before the page was loaded again. Returns whether there was anything for this user. */
export function loadSavedScreen(): boolean {
  if (scrollMark) return false;
  let raw: string | null = null;
  try {
    raw = window.sessionStorage.getItem(STORAGE_KEY);
  } catch {}
  const saved = parseScreen(raw, pageUserId());
  if (!saved) return false;
  for (const [key, value] of saved.values) values.set(key, value);
  scrollMark = saved.mark;
  return true;
}

let firstScreen = true;

/** Whether the browser's Back loaded this very page from the server, instead of Next.js showing it again. */
export function loadedByBack(): boolean {
  const first = firstScreen;
  firstScreen = false;
  const [entry] = performance.getEntriesByType("navigation") as PerformanceNavigationTiming[];
  if (!first || entry?.type !== "back_forward" || new URL(entry.name).pathname !== window.location.pathname) return false;
  poppedAt = Date.now();
  return true;
}
