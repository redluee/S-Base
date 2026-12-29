import { afterEach, beforeEach, describe, expect, it } from "bun:test";
import { api, ApiError } from "@/lib/api";
import type { FullWorkoutSession, SessionExercise } from "@backend/types/shared";
import { getOfflineSession, saveOfflineSession } from "./offline-workout";
import { resetSessionSyncCoordination } from "./offline-sync-coordination";
import { stageExerciseEdit } from "./session-edit-sync";
import { forgetSession, leavePage, rememberSession, restoreSession } from "./session-memory";

function exercise(id: number, completed: number): SessionExercise {
  return { sessionExerciseId: id, exerciseName: "Squat", sortOrder: 0, sets: [{ setNumber: 1, reps: 5, completed }] };
}

function session(overrides: Partial<FullWorkoutSession> = {}): FullWorkoutSession {
  return {
    sessionId: 7,
    userId: 1,
    name: "Vrije training",
    startedAt: "2026-08-12T10:00:00Z",
    completedAt: null,
    notes: null,
    templateId: null,
    pausedAt: null,
    pausedSeconds: 0,
    exercises: [exercise(50, 0)],
    ...overrides,
  };
}

type Payload = Partial<Pick<FullWorkoutSession, "name" | "pausedAt" | "pausedSeconds" | "exercises">>;

describe("saving an edited workout", () => {
  const original = api.workouts.sessions.update;
  const names = ["window", "navigator", "localStorage"] as const;
  const saved = names.map((name) => Object.getOwnPropertyDescriptor(globalThis, name));
  let sent: Payload[];
  let respond: (payload: Payload) => FullWorkoutSession;

  beforeEach(() => {
    const store = new Map<string, string>();
    const localStorage = {
      get length() {
        return store.size;
      },
      key: (i: number) => [...store.keys()][i] ?? null,
      getItem: (key: string) => store.get(key) ?? null,
      setItem: (key: string, value: string) => void store.set(key, value),
      removeItem: (key: string) => void store.delete(key),
    };
    Object.defineProperty(globalThis, "window", { value: {}, writable: true, configurable: true });
    Object.defineProperty(globalThis, "navigator", { value: { onLine: true }, writable: true, configurable: true });
    Object.defineProperty(globalThis, "localStorage", { value: localStorage, writable: true, configurable: true });
    resetSessionSyncCoordination();
    sent = [];
    respond = () => session();
    api.workouts.sessions.update = (async (_id: number, payload: Payload) => {
      sent.push(payload);
      return respond(payload);
    }) as typeof original;
  });
  afterEach(() => {
    forgetSession(7);
    api.workouts.sessions.update = original;
    names.forEach((name, i) => {
      const descriptor = saved[i];
      if (descriptor) Object.defineProperty(globalThis, name, descriptor);
      else Reflect.deleteProperty(globalThis, name);
    });
  });

  it("sends only the exercises when nothing else is waiting", async () => {
    await stageExerciseEdit(session({ exercises: [exercise(50, 1)] }))();
    expect(Object.keys(sent[0])).toEqual(["exercises"]);
    expect(getOfflineSession(7)).toBeNull();
  });

  it("sends a pause and a new name along that failed to reach the server before", async () => {
    const paused = session({ name: "Benen", pausedAt: "2026-08-12T10:10:00.000Z", pausedSeconds: 30 });
    saveOfflineSession(paused);
    await stageExerciseEdit({ ...paused, exercises: [exercise(50, 1)] })();
    expect(sent[0]).toMatchObject({ name: "Benen", pausedAt: "2026-08-12T10:10:00.000Z", pausedSeconds: 30 });
    expect(sent[0].exercises?.[0].sets?.[0].completed).toBe(1);
    expect(getOfflineSession(7)).toBeNull();
  });

  it("keeps the edit on the device when the request fails", async () => {
    respond = () => {
      throw new ApiError("offline", 503, {});
    };
    const result = await stageExerciseEdit(session({ exercises: [exercise(50, 1)] }))();
    expect(result).toBeNull();
    expect(getOfflineSession(7)?.session.exercises[0].sets[0].completed).toBe(1);
  });

  it("does not clear a newer edit when an older request finishes", async () => {
    const first = stageExerciseEdit(session({ name: "first" }));
    localStorage.removeItem("sbase_offline_session_7");
    await Bun.sleep(2);
    saveOfflineSession(session({ name: "second" }));
    await first();
    expect(getOfflineSession(7)?.session.name).toBe("second");
  });

  it("resends without an exercise the server no longer knows", async () => {
    respond = (payload) => {
      if (payload.exercises?.some((ex) => ex.sessionExerciseId === 51)) {
        throw new ApiError("workout.exerciseNotInSession", 400, {
          error: "workout.exerciseNotInSession",
          sessionExerciseId: 51,
        });
      }
      return session({ exercises: [exercise(50, 1)] });
    };
    const result = await stageExerciseEdit(session({ exercises: [exercise(50, 1), exercise(51, 1)] }))();
    expect(result?.exercises.map((ex) => ex.sessionExerciseId)).toEqual([50]);
    expect(getOfflineSession(7)).toBeNull();
  });

  it("restores the last known version when the browser shows an earlier page again", () => {
    const earlier = session();
    expect(restoreSession(earlier)).toBe(earlier);
    rememberSession(session({ exercises: [exercise(50, 1)] }));
    leavePage(earlier);
    expect(restoreSession(earlier).exercises[0].sets[0].completed).toBe(1);
  });

  it("prefers a new version from the server over what this tab knew, but not over unsent changes", () => {
    const opened = session({ notes: "N1" });
    rememberSession(opened);
    leavePage(opened);
    const visit = session({ notes: "N2", exercises: [exercise(50, 1), exercise(51, 0)] });
    expect(restoreSession(visit)).toBe(visit);
    saveOfflineSession(session({ name: "nog niet verstuurd" }));
    expect(restoreSession(visit).name).toBe("nog niet verstuurd");
  });
});
