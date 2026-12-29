import { describe, expect, it } from "bun:test";
import { dayKind, lastDays, weekTotals } from "./week-logic";

const week = [
  { date: "2026-03-16", count: 1 },
  { date: "2026-03-17", count: 0 },
  { date: "2026-03-18", count: 2 },
  { date: "2026-03-19", count: 0 },
];
const sports = [
  { date: "2026-03-17", sport: "volleyball" as const },
  { date: "2026-03-18", sport: "padel" as const },
  { date: "2026-03-10", sport: "volleyball" as const },
];

describe("week marks", () => {
  it("tells workouts, sports, both and rest apart", () => {
    expect(week.map((day) => dayKind(day, sports))).toEqual(["workout", "sport", "both", "rest"]);
  });

  it("counts days per kind within the week only", () => {
    expect(weekTotals({ week, sports })).toEqual({ workouts: 2, sports: 2 });
  });
});

describe("last days", () => {
  it("ends on the given day and crosses months", () => {
    expect(lastDays("2026-03-02", 4)).toEqual(["2026-02-27", "2026-02-28", "2026-03-01", "2026-03-02"]);
  });
});
