import { describe, expect, it } from "bun:test";
import {
  dayMonth,
  filmCount,
  formatAverage,
  genreBars,
  movieMeta,
  previousDay,
  RATING_VALUES,
  ratingWordKey,
  watchDateFor,
} from "./library-format";
import { clampOffset, resolveSwipe, shouldEngage, swipeThreshold } from "./library-swipe";

describe("rating words", () => {
  it("maps 1–5 to a word key and handles missing ratings", () => {
    expect(RATING_VALUES).toEqual([1, 2, 3, 4, 5]);
    expect(ratingWordKey(1, "empty")).toBe("movies.rating.1");
    expect(ratingWordKey(5, "empty")).toBe("movies.rating.5");
    expect(ratingWordKey(null, "empty")).toBe("empty");
    expect(ratingWordKey(9, "empty")).toBe("empty");
  });
});

describe("filmCount", () => {
  it("uses the singular for one film", () => {
    expect(filmCount(1)).toBe("1 film");
    expect(filmCount(0)).toBe("0 films");
    expect(filmCount(12)).toBe("12 films");
  });
});

describe("watch dates", () => {
  const noon = new Date("2026-03-01T11:00:00Z");

  it("computes the previous calendar day across months, leap years and DST", () => {
    expect(previousDay("2026-03-01")).toBe("2026-02-28");
    expect(previousDay("2024-03-01")).toBe("2024-02-29");
    expect(previousDay("2026-01-01")).toBe("2025-12-31");
    expect(previousDay("2026-03-30")).toBe("2026-03-29");
  });

  it("turns a Wanneer choice into watchedOn", () => {
    expect(watchDateFor("today", "", noon)).toBe("2026-03-01");
    expect(watchDateFor("yesterday", "", noon)).toBe("2026-02-28");
    expect(watchDateFor("pick", "2001-09-11", noon)).toBe("2001-09-11");
    expect(watchDateFor("unknown", "2001-09-11", noon)).toBeNull();
    expect(watchDateFor("today", "", new Date("2026-02-28T23:30:00Z"))).toBe("2026-03-01");
  });
});

describe("display helpers", () => {
  it("splits a date into day and short month", () => {
    expect(dayMonth("2026-12-06")).toEqual({ day: "06", month: "dec" });
    expect(dayMonth("2026-03-15")?.month).toBe("mrt");
    expect(dayMonth(null)).toBeNull();
  });

  it("joins year and runtime", () => {
    expect(movieMeta({ year: 2023, runtime: 124 })).toBe("2023 · 2u 4m");
    expect(movieMeta({ year: 2023, runtime: null })).toBe("2023");
    expect(movieMeta({ year: null, runtime: null })).toBe("");
  });

  it("scales genre bars to the tallest with a minimum", () => {
    expect(
      genreBars([
        { genre: "Drama", count: 20 },
        { genre: "Comedy", count: 10 },
        { genre: "Horror", count: 1 },
      ]).map((bar) => bar.percent),
    ).toEqual([100, 50, 8]);
    expect(genreBars([])).toEqual([]);
  });

  it("formats the average with a Dutch comma", () => {
    expect(formatAverage(4.2)).toBe("4,2");
    expect(formatAverage(4)).toBe("4,0");
    expect(formatAverage(null)).toBe("–");
  });
});

describe("swipe gesture", () => {
  it("engages only on mostly horizontal drags", () => {
    expect(shouldEngage(12, 2)).toBe(true);
    expect(shouldEngage(12, 10)).toBe(false);
    expect(shouldEngage(5, 0)).toBe(false);
  });

  it("only moves in directions with a handler, with resistance past the max", () => {
    expect(clampOffset(-50, 100, false, true)).toBe(0);
    expect(clampOffset(50, 100, false, true)).toBe(50);
    expect(clampOffset(-140, 100, true, false)).toBe(-110);
  });

  it("triggers past the threshold or on a flick", () => {
    const threshold = swipeThreshold(390);
    expect(threshold).toBe(117);
    expect(swipeThreshold(200)).toBe(88);
    expect(resolveSwipe(-120, threshold)).toBe("left");
    expect(resolveSwipe(120, threshold)).toBe("right");
    expect(resolveSwipe(-60, threshold)).toBeNull();
    expect(resolveSwipe(-60, threshold, -1)).toBe("left");
    expect(resolveSwipe(20, threshold, 2)).toBeNull();
  });
});
