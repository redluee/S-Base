import { describe, expect, it } from "bun:test";
import type { SessionExercise, SessionSet } from "@backend/types/shared";
import { equipmentLabels, setDisplay } from "./set-display";

const set = (values: Partial<SessionSet>): SessionSet => ({ setNumber: 1, completed: 1, ...values });
const exercise = (values: Partial<SessionExercise> = {}): SessionExercise => ({
  exerciseName: "Oefening",
  sortOrder: 0,
  category: "Free Weights",
  sets: [],
  ...values,
});

describe("setDisplay", () => {
  it("shows weight and reps in Dutch notation, with the RPE as a detail", () => {
    expect(setDisplay(set({ weight: 1020.5, reps: 8, rpe: 8.5 }), exercise())).toEqual({
      value: "1.020,5 kg × 8",
      details: ["RPE 8,5"],
    });
  });

  it("marks added weight and leaves out the weight of a plain bodyweight set", () => {
    const pullUp = exercise({ category: "Bodyweight" });
    expect(setDisplay(set({ weight: 10, reps: 6 }), pullUp).value).toBe("+10 kg × 6");
    expect(setDisplay(set({ weight: 0, reps: 12 }), pullUp).value).toBe("12 herh.");
  });

  it("shows assistance as a magnitude, never a negative or added weight", () => {
    const assisted = exercise({ category: "Bodyweight", isAssisted: 1 });
    expect(setDisplay(set({ weight: -12.5, reps: 8 }), assisted).value).toBe("12,5 kg × 8");
    expect(setDisplay(set({ weight: 20, reps: 8 }), assisted).value).toBe("20 kg × 8");
  });

  it("leads with distance for cardio", () => {
    const run = exercise({ category: "Cardio" });
    expect(setDisplay(set({ distance: 5.2, duration: 1725, heartRate: 150 }), run)).toEqual({
      value: "5,2 km",
      details: ["28:45", "150 bpm"],
    });
  });

  it("leads with time for a hold", () => {
    expect(setDisplay(set({ duration: 90, weight: 5 }), exercise({ category: "Functional" }))).toEqual({
      value: "1:30",
      details: ["+5 kg"],
    });
  });

  it("shows a dash for an empty set", () => {
    expect(setDisplay(set({}), exercise())).toEqual({ value: "—", details: [] });
  });
});

describe("equipmentLabels", () => {
  it("splits a list and drops empty values", () => {
    expect(equipmentLabels("barbell, none, Cable")).toEqual(["Barbell", "Cable"]);
    expect(equipmentLabels(null)).toEqual([]);
  });
});
