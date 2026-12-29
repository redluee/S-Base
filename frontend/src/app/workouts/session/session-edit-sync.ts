import type { FullWorkoutSession } from "@backend/types/shared";
import {
  clearOfflineSession,
  getOfflineSession,
  recordSyncFailure,
  saveOfflineSession,
  sendStagedExercises,
  syncOfflineSession,
} from "@/app/workouts/session/offline-workout";

// Stores an edited exercise list on the device right away and returns the request that
// brings it to the server. A change that was still waiting from an earlier failed request
// (name, notes, pause) is sent along, because this save replaces its stored copy.
export function stageExerciseEdit(session: FullWorkoutSession): () => Promise<FullWorkoutSession | null> {
  const id = session.sessionId;
  const hadPending = Boolean(getOfflineSession(id)?.pendingSync);
  saveOfflineSession(session, false);
  const revision = getOfflineSession(id)?.revision;

  return async () => {
    if (hadPending) return syncOfflineSession(id);
    try {
      const saved = await sendStagedExercises(id, session.exercises, revision);
      if (getOfflineSession(id)?.revision === revision) clearOfflineSession(id);
      return saved;
    } catch (err) {
      console.warn("Failed to sync exercises to server (saved offline)", err);
      if (recordSyncFailure(id, err) !== "dropped") return null;
      return (await syncOfflineSession(id)) ?? getOfflineSession(id)?.session ?? null;
    }
  };
}
