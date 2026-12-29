import { afterEach, describe, expect, it } from "bun:test";
import type { FullWorkoutSession, SessionExercise } from "@backend/types/shared";
import { findExerciseIndex, recordCreatedExerciseIds, resetSessionSyncCoordination } from "./offline-sync-coordination";

const exercise = (sessionExerciseId: number, exerciseName: string, sortOrder: number) =>
  ({ sessionExerciseId, exerciseName, sortOrder, sets: [] }) as unknown as SessionExercise;

describe("findExerciseIndex", () => {
  afterEach(resetSessionSyncCoordination);

  it("finds an exercise that was added offline before and after the page knows its real id", () => {
    const local = [exercise(1, "Squat", 0), exercise(-5, "Curl", 1)];
    const saved = [exercise(1, "Squat", 0), exercise(9, "Curl", 1)];
    expect(findExerciseIndex(7, local, -5)).toBe(1);
    recordCreatedExerciseIds(7, local, { exercises: saved } as unknown as FullWorkoutSession);
    expect(findExerciseIndex(7, local, -5)).toBe(1);
    expect(findExerciseIndex(7, saved, -5)).toBe(1);
    expect(findExerciseIndex(7, local, 9)).toBe(1);
    expect(findExerciseIndex(7, saved, 4)).toBe(-1);
    expect(findExerciseIndex(7, saved, null)).toBe(-1);
  });
});
