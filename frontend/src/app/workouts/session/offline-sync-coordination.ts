import type { FullWorkoutSession, SessionExercise } from "@backend/types/shared";

const sessionLocks = new Map<number, Promise<unknown>>();
const resolvedTempIds = new Map<number, Map<number, number>>();

// Every request that writes a session's exercise list must run through this lock.
// The server replaces the whole list: an exercise sent without an id is inserted and
// every stored exercise missing from the payload is deleted. Two overlapping writes
// that both carry a not-yet-created exercise would therefore create it twice and
// delete the copy whose id the page already holds.
export function withSessionSyncLock<T>(sessionId: number, task: () => Promise<T>): Promise<T> {
  const previous = sessionLocks.get(sessionId) ?? Promise.resolve();
  const run = previous.catch(() => undefined).then(task);
  const tail = run.catch(() => undefined);
  sessionLocks.set(sessionId, tail);
  void tail.then(() => {
    if (sessionLocks.get(sessionId) === tail) sessionLocks.delete(sessionId);
  });
  return run;
}

export function resolveTempExerciseId(sessionId: number, id: number | null | undefined): number | null | undefined {
  if (typeof id !== "number" || id >= 0) return id;
  return resolvedTempIds.get(sessionId)?.get(id) ?? id;
}

/** The position of an exercise, also when only one side already knows the id the server gave it. */
export function findExerciseIndex(sessionId: number, exercises: SessionExercise[], id: number | null): number {
  const wanted = resolveTempExerciseId(sessionId, id);
  if (wanted == null) return -1;
  return exercises.findIndex((ex) => resolveTempExerciseId(sessionId, ex.sessionExerciseId) === wanted);
}

export function resolveExerciseIds(sessionId: number, exercises: SessionExercise[]): SessionExercise[] {
  const map = resolvedTempIds.get(sessionId);
  if (!map || map.size === 0) return exercises;
  let changed = false;
  const result = exercises.map((ex) => {
    const resolved = ex.sessionExerciseId != null ? map.get(ex.sessionExerciseId) : undefined;
    if (resolved === undefined) return ex;
    changed = true;
    return { ...ex, sessionExerciseId: resolved };
  });
  return changed ? result : exercises;
}

export function recordCreatedExerciseIds(
  sessionId: number,
  sent: SessionExercise[],
  response: FullWorkoutSession | null | undefined
): void {
  const pending = sent.filter((ex) => typeof ex.sessionExerciseId === "number" && ex.sessionExerciseId < 0);
  if (pending.length === 0 || !response?.exercises) return;
  const knownIds = new Set(sent.map((ex) => ex.sessionExerciseId).filter((id) => typeof id === "number" && id > 0));
  const candidates = response.exercises.filter(
    (ex) => typeof ex.sessionExerciseId === "number" && !knownIds.has(ex.sessionExerciseId)
  );
  const claimed = new Set<number>();
  const map = resolvedTempIds.get(sessionId) ?? new Map<number, number>();
  for (const local of pending) {
    const match =
      candidates.find(
        (c) =>
          !claimed.has(c.sessionExerciseId!) &&
          c.exerciseName === local.exerciseName &&
          c.sortOrder === local.sortOrder
      ) ?? candidates.find((c) => !claimed.has(c.sessionExerciseId!) && c.exerciseName === local.exerciseName);
    if (!match) continue;
    claimed.add(match.sessionExerciseId!);
    map.set(local.sessionExerciseId!, match.sessionExerciseId!);
  }
  if (map.size > 0) resolvedTempIds.set(sessionId, map);
}

export function resetSessionSyncCoordination(): void {
  sessionLocks.clear();
  resolvedTempIds.clear();
}
