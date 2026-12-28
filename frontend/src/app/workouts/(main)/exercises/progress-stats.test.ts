import { describe, expect, it } from "bun:test";
import type { ExerciseProgressSession } from "@backend/types/workout";
import {
  availableMetrics,
  bestSet,
  filterByRange,
  formatSet,
  linePath,
  nearestIndex,
  progressSummary,
  statModeFor,
  timePositions,
  topValue,
} from "./progress-stats";

function session(id: number, startedAt: string, sets: Array<[number | null, number | null, number?]>) {
  return {
    sessionId: id,
    startedAt,
    sessionName: null,
    equipment: null,
    sets: sets.map(([reps, weight, completed = 1], i) => ({
      sessionId: id,
      startedAt,
      sessionName: null,
      exerciseName: "Squat",
      category: null,
      equipment: null,
      setNumber: i + 1,
      reps,
      weight,
      distance: null,
      duration: null,
      rpe: null,
      heartRate: null,
      completed,
    })),
  } as unknown as ExerciseProgressSession;
}

const a = session(1, "2026-01-01T10:00:00Z", [[8, 100], [6, 110]]);
const b = session(2, "2026-11-10T10:00:00Z", [[5, 120], [5, 140, 0]]);

describe("progress stats", () => {
  it("filters sessions by range", () => {
    const now = new Date("2026-11-20T00:00:00Z");
    expect(filterByRange([a, b], "1M", now)).toEqual([b]);
    expect(filterByRange([a, b], "1Y", now)).toEqual([a, b]);
    expect(filterByRange([a, b], "all", now)).toEqual([a, b]);
  });

  it("uses completed sets for the top value", () => {
    expect(topValue(b, "weight")).toBe(120);
    expect(statModeFor(a.sets)).toBe("weight");
  });

  it("summarises peak volume, reps and working weight", () => {
    const s = progressSummary([a, b], "weight");
    expect(s.latest).toBe(120);
    expect(s.delta).toBe(10);
    expect(s.peak).toEqual({ value: 1460, startedAt: a.startedAt });
    expect(s.completedReps).toBe(19);
    expect(s.workingWeight).toBe(110);
    expect(s.avgReps).toBeCloseTo(19 / 3);
  });

  it("charts volume, heaviest weight or total reps per session", () => {
    expect(progressSummary([a, b], "volume").values).toEqual([1460, 600]);
    expect(progressSummary([a, b], "weight").values).toEqual([110, 120]);
    expect(progressSummary([a, b], "reps").values).toEqual([14, 5]);
  });

  it("offers only metrics the exercise has data for", () => {
    expect(availableMetrics([a, b])).toEqual(["volume", "weight", "reps"]);
    expect(availableMetrics([session(3, a.startedAt, [[12, null]])])).toEqual(["reps"]);
    expect(availableMetrics([session(4, a.startedAt, [[null, null]])])).toEqual(["time"]);
  });

  it("spaces sessions by date", () => {
    expect(timePositions(["2026-01-01T10:00:00Z", "2026-01-02T10:00:00Z", "2026-01-11T10:00:00Z"])).toEqual([0, 0.1, 1]);
    expect(timePositions([a.startedAt])).toEqual([0.5]);
    expect(timePositions([a.startedAt, a.startedAt])).toEqual([0, 1]);
  });

  it("finds the session closest to the pointer", () => {
    expect(nearestIndex([0, 0.1, 1], 0.04)).toBe(0);
    expect(nearestIndex([0, 0.1, 1], 0.5)).toBe(1);
    expect(nearestIndex([0, 0.1, 1], 0.6)).toBe(2);
    expect(nearestIndex([0, 0.1, 1], -0.2)).toBe(0);
    expect(nearestIndex([0, 0.1, 1], 1.3)).toBe(2);
    expect(nearestIndex([0.5], 0)).toBe(0);
    expect(nearestIndex([0, 1, 1], 0.9)).toBe(2);
  });

  it("draws straight segments with lightly rounded corners", () => {
    expect(linePath([])).toBe("");
    expect(linePath([{ x: 0, y: 10 }])).toBe("M0,10");
    expect(linePath([{ x: 0, y: 10 }, { x: 20, y: 10 }, { x: 20, y: 0 }], 4)).toBe("M0,10 L16,10 Q20,10 20,6 L20,0");
  });
});

describe("formatSet", () => {
  const set = session(1, "2026-01-01", [[8, 60]]).sets[0];

  it("shows weight and reps", () => {
    expect(formatSet(set, "herh.")).toBe("60 kg × 8");
  });

  it("shows reps only without weight", () => {
    expect(formatSet({ ...set, weight: null }, "herh.")).toBe("8 herh.");
  });

  it("keeps the distance when a duration is logged too", () => {
    expect(formatSet({ ...set, reps: null, weight: null, distance: 5, duration: 90 }, "herh.")).toStartWith("5 km in ");
  });
});

describe("bestSet", () => {
  it("picks the heaviest set and breaks ties on reps", () => {
    const best = bestSet(
      [session(1, "2026-01-01", [[5, 80]]), session(2, "2026-02-01", [[8, 80], [10, 70]])],
      "weight"
    );
    expect([best?.set.weight, best?.set.reps, best?.startedAt]).toEqual([80, 8, "2026-02-01"]);
  });

  it("returns null when nothing was recorded", () => {
    expect(bestSet([session(1, "2026-01-01", [[null, null]])], "time")).toBeNull();
  });
});
