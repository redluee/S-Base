import { beforeEach, describe, expect, it } from "bun:test";
import { eq } from "drizzle-orm";
import db from "../../db/client";
import { workoutSessions } from "../../db/schema";
import { call, login } from "../../test-http";
import { setupTestDb } from "../../test-utils";
import { WorkoutService } from "./index";
import { finishedSession } from "./workout-test-utils";

const NOW = new Date("2026-06-30T12:00:00.000Z");

type SetInput = { reps?: number; weight?: number; distance?: number; duration?: number; completed?: number };

describe("top personal records", () => {
  let workout: WorkoutService;
  let adminId: number;
  let testerId: number;

  beforeEach(async () => {
    ({ adminId, testerId } = await setupTestDb());
    db.delete(workoutSessions).run();
    workout = new WorkoutService();
  });

  function train(day: string, exerciseName: string, sets: SetInput[], isAssisted = 0, userId = adminId) {
    const id = finishedSession(workout, userId, [
      {
        exerciseName,
        isAssisted,
        sortOrder: 0,
        sets: sets.map((set, i) => ({ setNumber: i + 1, completed: 1, ...set })),
      },
    ]);
    db.update(workoutSessions)
      .set({ startedAt: `${day}T10:00:00.000Z`, completedAt: `${day}T11:00:00.000Z` })
      .where(eq(workoutSessions.sessionId, id))
      .run();
    return id;
  }

  const top = () => workout.records.top(adminId, NOW);

  it("is empty without workouts and skips exercises done only once", () => {
    expect(top()).toEqual([]);
    train("2026-06-01", "Squat", [{ reps: 5, weight: 100 }]);
    expect(top()).toEqual([]);
  });

  it("reports the heaviest completed set, with most reps, from the session that set it first", () => {
    train("2026-06-01", "Squat", [{ reps: 3, weight: 100 }]);
    const id = train("2026-06-08", "squat ", [
      { reps: 5, weight: 100 },
      { reps: 1, weight: 140, completed: 0 },
    ]);
    train("2026-06-15", "Squat", [
      { reps: 5, weight: 100 },
      { reps: 12, weight: 60 },
    ]);
    expect(top()).toEqual([
      {
        exerciseName: "squat",
        type: "weight",
        value: 100,
        reps: 5,
        sessionId: id,
        startedAt: "2026-06-08T10:00:00.000Z",
      },
    ]);
  });

  it("picks the metric that fits the exercise", () => {
    for (const day of ["2026-06-01", "2026-06-02"]) {
      train(day, "Run", [{ distance: 5, duration: 1500 }]);
      train(day, "Plank", [{ duration: 90, reps: 10 }]);
      train(day, "Push-up", [{ reps: 20, weight: 0 }]);
    }
    train("2026-06-01", "Dip", [{ reps: 8, weight: 30 }], 1);
    train("2026-06-02", "Dip", [{ reps: 8, weight: -20 }], 1);
    const records = Object.fromEntries(top().map((r) => [r.exerciseName, [r.type, r.value]]));
    expect(records).toEqual({
      Run: ["distance", 5],
      Plank: ["duration", 90],
      "Push-up": ["reps", 20],
      Dip: ["assistance", 20],
    });
  });

  it("ranks unassisted reps above any assisted set", () => {
    train("2026-06-01", "Pull-up", [{ reps: 12, weight: 20 }], 1);
    train("2026-06-08", "Pull-up", [{ reps: 3 }]);
    expect(top()[0]).toMatchObject({ type: "reps", value: 3 });
  });

  it("returns the four exercises trained most in the last 90 days, then the latest trained", () => {
    for (const day of ["2025-01-01", "2025-01-02", "2025-01-03", "2025-01-04"]) train(day, "Old", [{ reps: 5 }]);
    for (const day of ["2025-02-01", "2025-02-02"]) train(day, "Less old", [{ reps: 5 }]);
    for (const day of ["2026-06-01", "2026-06-02"]) train(day, "Twice", [{ reps: 5 }]);
    for (const day of ["2026-05-01", "2026-05-02", "2026-05-03"]) train(day, "Thrice", [{ reps: 5 }]);
    for (const day of ["2026-06-03", "2026-06-04"]) train(day, "Twice later", [{ reps: 5 }]);
    expect(top().map((r) => r.exerciseName)).toEqual(["Thrice", "Twice later", "Twice", "Less old"]);
  });

  it("serves only the user's own records", async () => {
    for (const day of ["2026-06-01", "2026-06-02"]) {
      train(day, "Squat", [{ reps: 5, weight: 100 }]);
      train(day, "Bench", [{ reps: 5, weight: 80 }], 0, testerId);
    }
    const res = await call(await login("admin"), "GET", "/api/workouts/records");
    expect(res.status).toBe(200);
    expect(((await res.json()) as { exerciseName: string }[]).map((r) => r.exerciseName)).toEqual(["Squat"]);
  });
});
