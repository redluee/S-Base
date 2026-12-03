import { describe, expect, it } from "bun:test";
import { describeLastSets, suggestionContext } from "./exercise-suggestion-meta";

function set(values: { reps?: number | null; weight?: number | null; distance?: number | null; duration?: number | null }, setNumber = 1) {
  return {
    setNumber,
    reps: values.reps ?? null,
    weight: values.weight ?? null,
    distance: values.distance ?? null,
    duration: values.duration ?? null,
    rpe: null,
    heartRate: null,
  };
}

describe("describeLastSets", () => {
  it("summarises sets, reps and the heaviest weight in Dutch notation", () => {
    expect(describeLastSets([set({ reps: 8, weight: 40 }), set({ reps: 10, weight: 42.5 }, 2), set({ reps: 8, weight: 40 }, 3)])).toBe(
      "3 × 10 · 42,5 kg",
    );
  });

  it("uses a clock for timed sets and adds distance", () => {
    expect(describeLastSets([set({ duration: 45 }), set({ duration: 60 }, 2)])).toBe("2 × 1:00");
    expect(describeLastSets([set({ duration: 1800, distance: 5.2 })])).toBe("1 × 30:00 · 5,2 km");
  });

  it("returns null without useful values", () => {
    expect(describeLastSets([])).toBeNull();
    expect(describeLastSets(null)).toBeNull();
    expect(describeLastSets([set({})])).toBeNull();
  });
});

describe("suggestionContext", () => {
  it("joins category, equipment and the last result so similar names are distinguishable", () => {
    expect(
      suggestionContext({ category: "Free Weights", equipment: "Dumbbell", isAssisted: 0, lastSets: [set({ reps: 10, weight: 12 })] }),
    ).toBe("Vrije gewichten · Dumbbell · 1 × 10 · 12 kg");
    expect(suggestionContext({ category: "Bodyweight", equipment: null, isAssisted: 1, lastSets: [] })).toBe(
      "Lichaamsgewicht · Ondersteund",
    );
  });
});
