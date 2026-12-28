import { and, asc, eq, isNotNull } from "drizzle-orm";
import db from "../../db/client";
import { sessionExercises, sessionSets, workoutSessions } from "../../db/schema";
import { exerciseKey, signedWeight } from "../../shared/workout";
import { parseDateString } from "../../shared/dates";

const TOP_RECORDS = 4;
const RECENT_DAYS = 90;
const MIN_SESSIONS = 2;
const DAY_MS = 24 * 60 * 60 * 1000;

export interface ExerciseRecord {
  exerciseName: string;
  type: "weight" | "assistance" | "distance" | "duration" | "reps";
  value: number;
  reps: number | null;
  sessionId: number;
  startedAt: string;
}

export class WorkoutRecords {
  top(userId: number, now: Date = new Date()): ExerciseRecord[] {
    const byExercise = new Map<string, CompletedSet[]>();
    for (const set of this.completedSets(userId)) {
      const key = exerciseKey(set.exerciseName);
      const sets = byExercise.get(key);
      if (sets) sets.push(set);
      else byExercise.set(key, [set]);
    }

    const recentFrom = now.getTime() - RECENT_DAYS * DAY_MS;
    const candidates = [];
    for (const sets of byExercise.values()) {
      const sessions = new Map(sets.map((s) => [s.sessionId, parseDateString(s.startedAt).getTime()]));
      if (sessions.size < MIN_SESSIONS) continue;
      const record = bestRecord(sets);
      if (!record) continue;
      candidates.push({
        record,
        recentSessions: [...sessions.values()].filter((time) => time >= recentFrom).length,
        lastTrained: Math.max(...sessions.values()),
      });
    }

    return candidates
      .sort((a, b) => b.recentSessions - a.recentSessions || b.lastTrained - a.lastTrained)
      .slice(0, TOP_RECORDS)
      .map((candidate) => candidate.record);
  }

  private completedSets(userId: number) {
    return db
      .select({
        sessionId: workoutSessions.sessionId,
        startedAt: workoutSessions.startedAt,
        exerciseName: sessionExercises.exerciseName,
        isAssisted: sessionExercises.isAssisted,
        reps: sessionSets.reps,
        weight: sessionSets.weight,
        distance: sessionSets.distance,
        duration: sessionSets.duration,
      })
      .from(sessionSets)
      .innerJoin(sessionExercises, eq(sessionSets.sessionExerciseId, sessionExercises.sessionExerciseId))
      .innerJoin(workoutSessions, eq(sessionExercises.sessionId, workoutSessions.sessionId))
      .where(
        and(eq(workoutSessions.userId, userId), isNotNull(workoutSessions.completedAt), eq(sessionSets.completed, 1)),
      )
      .orderBy(asc(workoutSessions.startedAt), asc(sessionSets.setId))
      .all();
  }
}

type CompletedSet = ReturnType<WorkoutRecords["completedSets"]>[number];

function bestRecord(sets: CompletedSet[]): ExerciseRecord | null {
  const load = (s: CompletedSet) => signedWeight(s.weight, s.isAssisted) ?? 0;
  const topLoad = Math.max(...sets.map(load));
  if (topLoad !== 0) {
    const best = firstMax(
      sets.filter((s) => load(s) === topLoad),
      (s) => s.reps ?? 0,
    );
    return toRecord(best, topLoad > 0 ? "weight" : "assistance", Math.abs(topLoad), best.reps || null);
  }

  const unloaded = sets.filter((s) => load(s) === 0);
  for (const type of ["distance", "duration", "reps"] as const) {
    const best = firstMax(unloaded, (s) => s[type] ?? 0);
    const value = best[type] ?? 0;
    if (value > 0) return toRecord(best, type, value, null);
  }
  return null;
}

function firstMax(sets: CompletedSet[], score: (set: CompletedSet) => number): CompletedSet {
  return sets.reduce((best, set) => (score(set) > score(best) ? set : best));
}

function toRecord(set: CompletedSet, type: ExerciseRecord["type"], value: number, reps: number | null): ExerciseRecord {
  return {
    exerciseName: set.exerciseName.trim(),
    type,
    value,
    reps,
    sessionId: set.sessionId,
    startedAt: set.startedAt,
  };
}
