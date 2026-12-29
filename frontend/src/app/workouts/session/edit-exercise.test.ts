import { describe, expect, it } from "bun:test";
import type { SessionExercise } from "@backend/types/shared";
import { applyExerciseDraft } from "./edit-exercise";
import { buildEditDraft } from "./workout-session-helpers";

function squat(): SessionExercise {
  return {
    sessionExerciseId: 5,
    exerciseName: "Squat",
    sortOrder: 0,
    category: "resistance",
    equipment: "barbell",
    restTime: 90,
    sets: [
      { setId: 1, setNumber: 1, reps: 10, weight: 60, completed: 1 },
      { setId: 2, setNumber: 2, reps: 8, weight: 70, completed: 0 },
      { setId: 3, setNumber: 3, reps: 6, weight: 80, completed: 0 },
    ],
  };
}

const column = (ex: SessionExercise, field: "reps" | "weight" | "completed") => ex.sets.map((set) => set[field]);

describe("applyExerciseDraft", () => {
  it("leaves the sets alone when only the rest time changes", () => {
    const ex = squat();
    const result = applyExerciseDraft(ex, { ...buildEditDraft(ex), defaultRestTime: "02:00" }, "edit");
    expect(result.restTime).toBe(120);
    expect(column(result, "weight")).toEqual([60, 70, 80]);
    expect(column(result, "reps")).toEqual([10, 8, 6]);
    expect(column(result, "completed")).toEqual([1, 0, 0]);
  });

  it("applies a changed target to the sets that are still open", () => {
    const ex = squat();
    const result = applyExerciseDraft(ex, { ...buildEditDraft(ex), weight: "75", reps: "5" }, "edit");
    expect(column(result, "weight")).toEqual([60, 75, 75]);
    expect(column(result, "reps")).toEqual([10, 5, 5]);
  });

  it("copies the last set when sets are added and keeps completed sets when the name changes", () => {
    const ex = squat();
    const result = applyExerciseDraft(ex, { ...buildEditDraft(ex), name: "Back squat", sets: "4" }, "edit");
    expect(result.exerciseName).toBe("Back squat");
    expect(column(result, "weight")).toEqual([60, 70, 80, 80]);
    expect(column(result, "completed")).toEqual([1, 0, 0, 0]);
  });

  it("flips the weights when the exercise becomes assisted", () => {
    const ex = squat();
    const result = applyExerciseDraft(ex, { ...buildEditDraft(ex), isAssisted: true }, "edit");
    expect(result.isAssisted).toBe(1);
    expect(column(result, "weight")).toEqual([-60, -70, -80]);
  });

  it("clears a metric that is no longer tracked", () => {
    const ex = squat();
    const draft = buildEditDraft(ex);
    const result = applyExerciseDraft(ex, { ...draft, trackingFields: { ...draft.trackingFields, weight: false } }, "edit");
    expect(column(result, "weight")).toEqual([null, null, null]);
  });

  it("starts with fresh sets when the exercise is replaced", () => {
    const ex = squat();
    const result = applyExerciseDraft(ex, { ...buildEditDraft(ex), name: "Lunge", sets: "2", weight: "20" }, "replace");
    expect(column(result, "weight")).toEqual([20, 20]);
    expect(column(result, "completed")).toEqual([0, 0]);
  });
});
