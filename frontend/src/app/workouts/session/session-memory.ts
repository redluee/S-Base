import type { FullWorkoutSession } from "@backend/types/shared";
import { ensureExerciseIds, getOfflineSession } from "@/app/workouts/session/offline-workout";

// The browser's back button restores the page with the props it had when it was first
// opened. The server replaces the whole exercise list on every save, so continuing from
// those props would wipe every set logged since. The last known version wins instead.
// Any other visit brings new props from the server, which are newer than what this tab knew.
const lastKnown = new Map<number, FullWorkoutSession>();
const leftPages = new WeakSet<FullWorkoutSession>();

export function rememberSession(session: FullWorkoutSession): void {
  lastKnown.set(session.sessionId, session);
}

export function forgetSession(sessionId: number): void {
  lastKnown.delete(sessionId);
}

/** Call this when the page that was opened with these props closes. */
export function leavePage(fromPage: FullWorkoutSession): void {
  leftPages.add(fromPage);
}

export function restoreSession(fromPage: FullWorkoutSession): FullWorkoutSession {
  const offline = getOfflineSession(fromPage.sessionId);
  const known = leftPages.has(fromPage) ? lastKnown.get(fromPage.sessionId) : undefined;
  const newest = offline?.pendingSync && offline.session ? offline.session : known;
  if (!newest || newest === fromPage) return fromPage;
  return {
    ...fromPage,
    ...newest,
    exercises: ensureExerciseIds(newest.exercises ?? fromPage.exercises ?? []),
  };
}
