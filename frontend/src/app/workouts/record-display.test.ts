import { describe, expect, it } from "bun:test";
import type { ExerciseRecord } from "@backend/types/workout";
import { recordDisplay } from "./record-display";

const record = (overrides: Partial<ExerciseRecord>): ExerciseRecord => ({
  exerciseName: "Squat",
  type: "weight",
  value: 100,
  reps: null,
  sessionId: 1,
  startedAt: "2026-06-01T10:00:00.000Z",
  ...overrides,
});

describe("recordDisplay", () => {
  it("shows weight with its reps", () => {
    expect(recordDisplay(record({ value: 102.5, reps: 5 }))).toEqual({ value: "102,5", unit: "kg", detail: "× 5" });
    expect(recordDisplay(record({})).detail).toBeNull();
  });

  it("names assistance so it does not read as lifted weight", () => {
    expect(recordDisplay(record({ type: "assistance", value: 20, reps: 8 })).detail).toBe("assistentie");
  });

  it("formats distance, duration and reps", () => {
    expect(recordDisplay(record({ type: "distance", value: 5 }))).toEqual({ value: "5", unit: "km", detail: null });
    expect(recordDisplay(record({ type: "duration", value: 90 }))).toEqual({ value: "1:30", unit: null, detail: null });
    expect(recordDisplay(record({ type: "reps", value: 20 }))).toEqual({ value: "20", unit: "herh.", detail: null });
  });
});
