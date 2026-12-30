import { describe, expect, it } from "bun:test";
import { dayKindFor, groupByDay, weekColumns, weeklyCounts, weekStreaks, yearsWithActivity } from "./activity-logic";

const days = groupByDay({
  workouts: [{ sessionId: 1, name: null, date: "2026-03-02" }],
  sportDays: [
    { date: "2026-03-02", sportId: 7 },
    { date: "2026-03-10", sportId: 8 },
    { date: "2025-11-04", sportId: 7 },
  ],
});

describe("activity logic", () => {
  it("tells what a day held, for the chosen filter", () => {
    expect(dayKindFor(days.get("2026-03-02"), "all")).toBe("both");
    expect(dayKindFor(days.get("2026-03-02"), "workout")).toBe("workout");
    expect(dayKindFor(days.get("2026-03-02"), 7)).toBe("sport");
    expect(dayKindFor(days.get("2026-03-02"), 8)).toBe("rest");
    expect(dayKindFor(days.get("2026-03-03"), "all")).toBe("rest");
  });

  it("lays out 53 weeks ending today, without future days", () => {
    const columns = weekColumns("recent", "2026-03-11");
    expect(columns).toHaveLength(53);
    expect(columns.at(-1)).toEqual(["2026-03-09", "2026-03-10", "2026-03-11", null, null, null, null]);
  });

  it("keeps a whole past year inside its own dates", () => {
    const dates = weekColumns(2025, "2026-03-11").flat().filter(Boolean);
    expect(dates[0]).toBe("2025-01-01");
    expect(dates.at(-1)).toBe("2025-12-31");
    expect(dates).toHaveLength(365);
  });

  it("counts weekly streaks and does not break on a week without activity yet", () => {
    expect(weekStreaks(days, "all", "2026-03-11")).toEqual({ current: 2, longest: 2 });
    expect(weekStreaks(days, "all", "2026-03-17")).toEqual({ current: 2, longest: 2 });
    expect(weekStreaks(days, "all", "2026-03-24")).toEqual({ current: 0, longest: 2 });
    expect(weekStreaks(days, 7, "2026-03-11")).toEqual({ current: 1, longest: 1 });
  });

  it("counts active days per week and lists the years", () => {
    const columns = weekColumns("recent", "2026-03-11");
    expect(weeklyCounts(columns, days, "all").slice(-2)).toEqual([1, 1]);
    expect(yearsWithActivity(days, "2026-03-11")).toEqual([2026, 2025]);
  });
});
