import { and, asc, eq, isNotNull } from "drizzle-orm";
import db from "../../db/client";
import { sessionExercises, sessionSets, workoutSessions } from "../../db/schema";
import { activeSeconds, effectiveVolume, exerciseKey } from "../../shared/workout";

const RECORD_TYPES = ["volume", "duration", "sets", "exercises"] as const;

export interface WorkoutRecord {
  type: (typeof RECORD_TYPES)[number];
  value: number;
  sessionId: number;
  sessionName: string | null;
  startedAt: string;
}

export class WorkoutRecords {
  best(userId: number): WorkoutRecord[] {
    const totals = this.sessionTotals(userId);
    return RECORD_TYPES.flatMap((type) => {
      if (totals.length === 0) return [];
      const best = totals.reduce((top, session) => (session[type] > top[type] ? session : top));
      if (best[type] <= 0) return [];
      const { sessionId, sessionName, startedAt } = best;
      return [{ type, value: best[type], sessionId, sessionName, startedAt }];
    });
  }

  private sessionTotals(userId: number) {
    const completed = and(eq(workoutSessions.userId, userId), isNotNull(workoutSessions.completedAt));
    const sessions = db
      .select()
      .from(workoutSessions)
      .where(completed)
      .orderBy(asc(workoutSessions.startedAt), asc(workoutSessions.sessionId))
      .all();
    const sets = db
      .select({
        sessionId: sessionExercises.sessionId,
        exerciseName: sessionExercises.exerciseName,
        reps: sessionSets.reps,
        weight: sessionSets.weight,
      })
      .from(sessionSets)
      .innerJoin(sessionExercises, eq(sessionSets.sessionExerciseId, sessionExercises.sessionExerciseId))
      .innerJoin(workoutSessions, eq(sessionExercises.sessionId, workoutSessions.sessionId))
      .where(and(completed, eq(sessionSets.completed, 1)))
      .all();
    const setsBySession = Map.groupBy(sets, (set) => set.sessionId);

    return sessions.map((session) => {
      const done = setsBySession.get(session.sessionId) ?? [];
      return {
        sessionId: session.sessionId,
        sessionName: session.name,
        startedAt: session.startedAt,
        volume: done.reduce((sum, set) => sum + effectiveVolume(set.weight, set.reps), 0),
        duration: done.length > 0 ? Math.round(activeSeconds(session, 0)) : 0,
        sets: done.length,
        exercises: new Set(done.map((set) => exerciseKey(set.exerciseName))).size,
      };
    });
  }
}
