import { describe, expect, it } from "bun:test";
import { syntheticYear } from "./synthetic-items";
import { groupByDay, timelineRows, type TimelineDay } from "./timeline-helpers";
import { hasOlder, initialOldest, olderOldest, visibleDays } from "./timeline-window";

const end = new Date(2026, 11, 21, 23).getTime();
const year = syntheticYear(end);

function sized(counts: number[]): TimelineDay[] {
  return counts.map((n, i) => ({ day: `2026-01-${String(i + 1).padStart(2, "0")}`, rows: Array(n).fill(null) }));
}

describe("timeline window", () => {
  it("starts with at least 14 days and 150 rows, whichever is more", () => {
    const light = sized(Array(30).fill(2));
    expect(visibleDays(light, initialOldest(light))).toHaveLength(30);
    const heavy = sized(Array(30).fill(50));
    expect(visibleDays(heavy, initialOldest(heavy))).toHaveLength(14);
    const sparse = sized(Array(60).fill(5));
    const shown = visibleDays(sparse, initialOldest(sparse));
    expect(shown).toHaveLength(30);
    expect(shown.reduce((n, d) => n + d.rows.length, 0)).toBe(150);
  });

  it("loads older chunks until the first day and reports when nothing is left", () => {
    const days = sized(Array(30).fill(20));
    const first = initialOldest(days);
    expect(hasOlder(days, first)).toBe(true);
    const second = olderOldest(days, first ?? "");
    expect(visibleDays(days, second)).toHaveLength(28);
    const third = olderOldest(days, second);
    expect(third).toBe(days[0]?.day);
    expect(hasOlder(days, third)).toBe(false);
    expect(olderOldest(days, third)).toBe(third);
    expect(initialOldest([])).toBeNull();
    expect(hasOlder([], null)).toBe(false);
  });

  it("keeps the window when new days are appended", () => {
    const days = sized(Array(30).fill(20));
    const oldest = initialOldest(days);
    const more = [...days, { day: "2026-02-01", rows: [] }];
    expect(visibleDays(more, oldest)).toHaveLength(15);
  });
});

describe("timeline speed with a year of entries", () => {
  it("builds rows and days for ~3,650 items within budget", () => {
    expect(year).toHaveLength(3650);
    timelineRows(year, { kind: "all" });
    const started = performance.now();
    const days = groupByDay(timelineRows(year, { kind: "all" }));
    const oldest = initialOldest(days);
    const shown = visibleDays(days, oldest);
    const elapsed = performance.now() - started;
    console.log(`timelineRows + groupByDay + window over ${year.length} items: ${elapsed.toFixed(2)} ms`);
    expect(days.length).toBe(365);
    expect(shown.reduce((n, d) => n + d.rows.length, 0)).toBeLessThan(200);
    expect(elapsed).toBeLessThan(50);
  });

  it("filters a year by context within budget", () => {
    const started = performance.now();
    const rows = timelineRows(year, { kind: "context", context: "work" });
    expect(performance.now() - started).toBeLessThan(50);
    expect(rows.length).toBeGreaterThan(0);
  });
});
