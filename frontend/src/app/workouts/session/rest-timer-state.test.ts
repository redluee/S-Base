import { describe, expect, test } from "bun:test";
import type { SessionExercise } from "@backend/types/shared";
import {
  nextRestSetNumber,
  restExerciseAfterMove,
  restExerciseAfterRemoval,
  restFillScale,
} from "@/app/workouts/session/rest-timer-state";

function exercise(completed: number[]): SessionExercise {
  return { sets: completed.map((c, i) => ({ setNumber: i + 1, completed: c })) } as unknown as SessionExercise;
}

describe("restFillScale", () => {
  test("is full while no rest is running", () => {
    expect(restFillScale(false, 0, 90)).toBe(1);
    expect(restFillScale(true, 10, 0)).toBe(1);
  });

  test("runs one second ahead so the bar is empty exactly when rest ends", () => {
    expect(restFillScale(true, 90, 90)).toBeCloseTo(89 / 90);
    expect(restFillScale(true, 1, 90)).toBe(0);
  });

  test("never exceeds a full bar", () => {
    expect(restFillScale(true, 120, 90)).toBe(1);
  });
});

describe("nextRestSetNumber", () => {
  test("finds the first open set after the rested one", () => {
    expect(nextRestSetNumber(exercise([1, 0, 0]), 0)).toBe(2);
    expect(nextRestSetNumber(exercise([1, 1, 0]), 0)).toBe(3);
  });

  test("ignores earlier open sets and missing data", () => {
    expect(nextRestSetNumber(exercise([0, 1]), 1)).toBeNull();
    expect(nextRestSetNumber(undefined, 0)).toBeNull();
    expect(nextRestSetNumber(exercise([1, 0]), null)).toBeNull();
  });
});

describe("rest exercise index", () => {
  test("follows an exercise that swaps places", () => {
    expect(restExerciseAfterMove(1, 1, 2)).toBe(2);
    expect(restExerciseAfterMove(2, 1, 2)).toBe(1);
    expect(restExerciseAfterMove(0, 1, 2)).toBe(0);
  });

  test("shifts or clears when an exercise is removed", () => {
    expect(restExerciseAfterRemoval(2, 0)).toBe(1);
    expect(restExerciseAfterRemoval(0, 2)).toBe(0);
    expect(restExerciseAfterRemoval(1, 1)).toBeNull();
  });
});
