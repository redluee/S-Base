import { beforeEach, describe, expect, it } from "bun:test";
import { eq } from "drizzle-orm";
import db from "../../db/client";
import { workoutSessions } from "../../db/schema";
import { call, login } from "../../test-http";
import { setupTestDb } from "../../test-utils";
import { WorkoutService } from "./index";
import { finishedSession } from "./workout-test-utils";

type SetInput = { reps?: number; weight?: number; completed?: number };

describe("workout records", () => {
  let workout: WorkoutService;
  let adminId: number;
  let testerId: number;

  beforeEach(async () => {
    ({ adminId, testerId } = await setupTestDb());
    db.delete(workoutSessions).run();
    workout = new WorkoutService();
  });

  function train(
    day: string,
    minutes: number,
    exercises: Record<string, SetInput[]>,
    userId = adminId,
    isAssisted = 0,
  ) {
    const id = finishedSession(
      workout,
      userId,
      Object.entries(exercises).map(([exerciseName, sets], sortOrder) => ({
        exerciseName,
        isAssisted,
        sortOrder,
        sets: sets.map((set, i) => ({ setNumber: i + 1, completed: 1, ...set })),
      })),
    );
    const start = Date.parse(`${day}T10:00:00.000Z`);
    db.update(workoutSessions)
      .set({
        name: day,
        startedAt: new Date(start).toISOString(),
        completedAt: new Date(start + minutes * 60_000).toISOString(),
      })
      .where(eq(workoutSessions.sessionId, id))
      .run();
    return id;
  }

  const best = () => workout.records.best(adminId).map((r) => [r.type, r.value, r.sessionId]);

  it("is empty without completed sets", () => {
    expect(best()).toEqual([]);
    train("2026-06-01", 600, { Squat: [{ reps: 5, weight: 100, completed: 0 }] });
    expect(best()).toEqual([]);
  });

  it("finds the best workout for each metric", () => {
    const heavy = train("2026-06-01", 30, { Squat: [{ reps: 10, weight: 100 }] });
    const long = train("2026-06-02", 90, { Squat: [{ reps: 5, weight: 50 }] });
    const sets = train("2026-06-03", 20, { Squat: Array(5).fill({ reps: 1, weight: 50 }) });
    const varied = train("2026-06-04", 20, { Squat: [{ reps: 1 }], Row: [{ reps: 1 }], Dip: [{ reps: 1 }] });
    expect(best()).toEqual([
      ["volume", 1000, heavy],
      ["duration", 5400, long],
      ["sets", 5, sets],
      ["exercises", 3, varied],
    ]);
  });

  it("counts only completed sets, ignores assistance in volume and leaves out empty metrics", () => {
    const exercises = {
      "Pull-up": [
        { reps: 8, weight: -20 },
        { reps: 8, weight: -10, completed: 0 },
      ],
      "pull-up ": [{ reps: 5 }],
    };
    const id = train("2026-06-01", 30, exercises, adminId, 1);
    expect(best()).toEqual([
      ["duration", 1800, id],
      ["sets", 2, id],
      ["exercises", 1, id],
    ]);
  });

  it("keeps the first workout when a later one only equals it", () => {
    const first = train("2026-06-01", 30, { Squat: [{ reps: 5, weight: 100 }] });
    train("2026-06-08", 30, { Squat: [{ reps: 5, weight: 100 }] });
    expect(new Set(best().map(([, , id]) => id))).toEqual(new Set([first]));
  });

  it("serves only the user's own records", async () => {
    const own = train("2026-06-01", 30, { Squat: [{ reps: 5, weight: 100 }] });
    train("2026-06-02", 90, { Bench: [{ reps: 50, weight: 100 }] }, testerId);
    const res = await call(await login("admin"), "GET", "/api/workouts/records");
    expect(res.status).toBe(200);
    const records = (await res.json()) as { sessionId: number }[];
    expect(records.map((r) => r.sessionId)).toEqual([own, own, own, own]);
  });
});
