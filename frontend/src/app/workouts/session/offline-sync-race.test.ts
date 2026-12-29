import { afterEach, beforeEach, describe, expect, it } from "bun:test";
import { api, ApiError } from "@/lib/api";
import type { FullWorkoutSession, SessionExercise } from "@backend/types/shared";
import {
  clearOfflineSession,
  createTempExerciseId,
  getOfflineSession,
  readSyncWarnings,
  saveOfflineSession,
  sendSessionExercises,
  syncAllPendingOfflineSessions,
  syncOfflineSession,
} from "./offline-workout";
import { resetSessionSyncCoordination } from "./offline-sync-coordination";
import { stageExerciseEdit } from "./session-edit-sync";

class MockLocalStorage {
  private store: Record<string, string> = {};
  get length() {
    return Object.keys(this.store).length;
  }
  getItem(key: string) {
    return this.store[key] ?? null;
  }
  setItem(key: string, val: string) {
    this.store[key] = val;
  }
  removeItem(key: string) {
    delete this.store[key];
  }
  key(i: number) {
    return Object.keys(this.store)[i] ?? null;
  }
}

type Payload = { exercises?: { sessionExerciseId?: number; exerciseName: string; sortOrder: number }[] };
type Row = { sessionExerciseId: number; exerciseName: string; sortOrder: number };

function session(exercises: SessionExercise[]): FullWorkoutSession {
  return {
    sessionId: 7,
    userId: 1,
    name: "Vrije training",
    startedAt: "2026-08-12T10:00:00Z",
    completedAt: null,
    notes: null,
    templateId: null,
    exercises,
  };
}

function exercise(id: number, name: string, sortOrder: number, reps = 10): SessionExercise {
  return { sessionExerciseId: id, exerciseName: name, sortOrder, sets: [{ setNumber: 1, reps, completed: 0 }] };
}

// Mirrors WorkoutSessions.update: ids must exist, missing exercises are deleted, id-less ones inserted.
function fakeServer() {
  let nextId = 100;
  let rows: Row[] = [{ sessionExerciseId: 50, exerciseName: "Bench", sortOrder: 0 }];
  const gates: (() => void)[] = [];
  let holdResponses = false;
  let calls = 0;
  const handle = async (_id: number, payload: Payload) => {
    calls++;
    for (const ex of payload.exercises ?? []) {
      if (ex.sessionExerciseId && !rows.some((r) => r.sessionExerciseId === ex.sessionExerciseId)) {
        throw new ApiError("workout.exerciseNotInSession", 400, {
          error: "workout.exerciseNotInSession",
          sessionExerciseId: ex.sessionExerciseId,
        });
      }
    }
    rows = (payload.exercises ?? []).map((ex) => ({
      sessionExerciseId: ex.sessionExerciseId ?? nextId++,
      exerciseName: ex.exerciseName,
      sortOrder: ex.sortOrder,
    }));
    const response = session(rows.map((r) => exercise(r.sessionExerciseId, r.exerciseName, r.sortOrder)));
    if (holdResponses) await new Promise<void>((resolve) => gates.push(resolve));
    return response;
  };
  return {
    handle,
    rows: () => rows,
    received: async (count: number) => {
      while (calls < count) await Promise.resolve();
    },
    hold: (value: boolean) => {
      holdResponses = value;
    },
    release: () => gates.splice(0).forEach((g) => g()),
  };
}

describe("Adding an exercise while a background sync runs", () => {
  const original = api.workouts.sessions.update;
  const names = ["window", "navigator", "localStorage"] as const;
  const saved = names.map((name) => Object.getOwnPropertyDescriptor(globalThis, name));

  beforeEach(() => {
    Object.defineProperty(globalThis, "window", { value: {}, writable: true, configurable: true });
    Object.defineProperty(globalThis, "navigator", { value: { onLine: true }, writable: true, configurable: true });
    Object.defineProperty(globalThis, "localStorage", { value: new MockLocalStorage(), writable: true, configurable: true });
    resetSessionSyncCoordination();
  });
  afterEach(() => {
    api.workouts.sessions.update = original;
    names.forEach((name, i) => {
      const descriptor = saved[i];
      if (descriptor) Object.defineProperty(globalThis, name, descriptor);
      else Reflect.deleteProperty(globalThis, name);
    });
  });

  it("keeps the new exercise when the interval sync overlaps its creation request", async () => {
    const server = fakeServer();
    api.workouts.sessions.update = server.handle as typeof original;

    const added = [exercise(50, "Bench", 0), exercise(createTempExerciseId(), "Squat", 1)];
    saveOfflineSession(session(added));
    server.hold(true);
    const addRequest = sendSessionExercises(7, added);
    const background = syncAllPendingOfflineSessions();
    await server.received(1);
    for (let i = 0; i < 10; i++) await Promise.resolve();
    server.hold(false);
    server.release();
    const afterAdd = await addRequest;
    clearOfflineSession(7);
    await background;
    server.release();

    const edited = (afterAdd.exercises ?? []).map((ex) =>
      ex.exerciseName === "Squat" ? { ...ex, sets: [{ setNumber: 1, reps: 12, completed: 1 }] } : ex
    );
    saveOfflineSession(session(edited));
    const afterEdit = await sendSessionExercises(7, edited);

    expect(afterEdit.exercises?.map((ex) => ex.exerciseName)).toEqual(["Bench", "Squat"]);
    expect(server.rows().map((r) => r.exerciseName)).toEqual(["Bench", "Squat"]);
    expect(readSyncWarnings()).toEqual([]);
  });

  it("sends the server id for a temp exercise once its creation was acknowledged", async () => {
    const server = fakeServer();
    const payloads: Payload[] = [];
    api.workouts.sessions.update = (async (id: number, payload: Payload) => {
      payloads.push(payload);
      return server.handle(id, payload);
    }) as typeof original;

    const tempId = createTempExerciseId();
    const added = [exercise(50, "Bench", 0), exercise(tempId, "Squat", 1)];
    const first = await sendSessionExercises(7, added);
    const squatId = first.exercises?.find((ex) => ex.exerciseName === "Squat")?.sessionExerciseId;

    const staleEdit = [exercise(50, "Bench", 0), exercise(tempId, "Squat", 1, 12)];
    saveOfflineSession(session(staleEdit));
    await syncOfflineSession(7);

    expect(payloads[1].exercises?.[1].sessionExerciseId).toBe(squatId);
    expect(server.rows().map((r) => r.sessionExerciseId)).toEqual([50, squatId!]);
    expect(getOfflineSession(7)).toBeNull();
  });

  it("takes out an exercise that was removed elsewhere, also when it is stored under its temporary id", async () => {
    const server = fakeServer();
    let calls = 0;
    api.workouts.sessions.update = (async (id: number, payload: Payload) => {
      calls++;
      if (calls > 5) throw new TypeError("Failed to fetch");
      return server.handle(id, payload);
    }) as typeof original;

    const tempId = createTempExerciseId();
    await sendSessionExercises(7, [exercise(50, "Bench", 0), exercise(tempId, "Squat", 1)]);
    await server.handle(7, { exercises: [{ sessionExerciseId: 50, exerciseName: "Bench", sortOrder: 0 }] });
    saveOfflineSession(session([exercise(50, "Bench", 0), exercise(tempId, "Squat", 1, 12)]));
    await syncOfflineSession(7);

    expect(calls).toBe(3);
    expect(server.rows().map((r) => r.exerciseName)).toEqual(["Bench"]);
    expect(readSyncWarnings()).toHaveLength(1);
    expect(getOfflineSession(7)).toBeNull();
  });

  it("does not send an edit anymore when a newer one already reached the server", async () => {
    const server = fakeServer();
    api.workouts.sessions.update = server.handle as typeof original;

    const sendFirst = stageExerciseEdit(session([exercise(50, "Bench", 0)]));
    const sendSecond = stageExerciseEdit(session([exercise(50, "Bench", 0), exercise(createTempExerciseId(), "Squat", 1)]));
    const background = syncOfflineSession(7);
    await sendFirst();
    await sendSecond();
    await background;

    expect(server.rows().map((r) => r.exerciseName)).toEqual(["Bench", "Squat"]);
  });

  it("does not clear local edits made while a sync was in flight", async () => {
    const server = fakeServer();
    api.workouts.sessions.update = server.handle as typeof original;

    saveOfflineSession(session([exercise(50, "Bench", 0)]));
    server.hold(true);
    const pending = syncOfflineSession(7);
    await server.received(1);
    saveOfflineSession(session([exercise(50, "Bench", 0), exercise(createTempExerciseId(), "Squat", 1)]));
    server.hold(false);
    server.release();
    await pending;

    expect(getOfflineSession(7)?.session.exercises.map((ex) => ex.exerciseName)).toEqual(["Bench", "Squat"]);
  });
});
