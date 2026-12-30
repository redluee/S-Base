import { describe, expect, it } from "bun:test";
import { lastDays, weekStart } from "@/components/sports/days";
import { dayKind, weekTotals } from "./week-logic";

const week = [
  { date: "2026-03-16", count: 1 },
  { date: "2026-03-17", count: 0 },
  { date: "2026-03-18", count: 2 },
  { date: "2026-03-19", count: 0 },
];
const sports = [
  { date: "2026-03-17", sportId: 1 },
  { date: "2026-03-18", sportId: 2 },
  { date: "2026-03-10", sportId: 1 },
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

describe("week start", () => {
  it("is the Monday of the week, also on a Sunday", () => {
    expect(weekStart("2026-03-22")).toBe("2026-03-16");
    expect(weekStart("2026-03-16")).toBe("2026-03-16");
  });
});
