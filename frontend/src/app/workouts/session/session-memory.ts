import type { FullWorkoutSession } from "@backend/types/shared";
import { ensureExerciseIds, getOfflineSession } from "@/app/workouts/session/offline-workout";

// The browser's back button restores the page with the props it had when it was first
// opened. The server replaces the whole exercise list on every save, so continuing from
// those props would wipe every set logged since. The last known version wins instead.
const lastKnown = new Map<number, FullWorkoutSession>();

export function rememberSession(session: FullWorkoutSession): void {
  lastKnown.set(session.sessionId, session);
}

export function forgetSession(sessionId: number): void {
  lastKnown.delete(sessionId);
}

export function restoreSession(fromPage: FullWorkoutSession): FullWorkoutSession {
  const offline = getOfflineSession(fromPage.sessionId);
  const newest = offline?.pendingSync && offline.session ? offline.session : lastKnown.get(fromPage.sessionId);
  if (!newest || newest === fromPage) return fromPage;
  return {
    ...fromPage,
    ...newest,
    exercises: ensureExerciseIds(newest.exercises ?? fromPage.exercises ?? []),
  };
}
