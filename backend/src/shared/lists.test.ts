import { describe, expect, it } from "bun:test";
import {
  buildRunSnapshot,
  checkDay,
  type GroupSchedule,
  isDueOn,
  normalizeLine,
  normalizeUrl,
  runProgress,
  weekdayOf,
  wishPrice,
  wishTotal,
} from "./lists";

describe("normalizeLine", () => {
  it("collapses whitespace", () => {
    expect(normalizeLine("  a \n  b\t c ")).toBe("a b c");
  });
});

describe("normalizeUrl", () => {
  it("adds https and accepts http", () => {
    expect(normalizeUrl("example.com/a")).toBe("https://example.com/a");
    expect(normalizeUrl("http://example.com")).toBe("http://example.com/");
  });

  it("rejects other schemes, spaces, hosts without a dot and overlong values", () => {
    expect(normalizeUrl("javascript:alert(1)")).toBeNull();
    expect(normalizeUrl("ftp://example.com")).toBeNull();
    expect(normalizeUrl("two words.com")).toBeNull();
    expect(normalizeUrl("localhost")).toBeNull();
    expect(normalizeUrl("")).toBeNull();
    expect(normalizeUrl(`https://example.com/${"a".repeat(4000)}`)).toBeNull();
  });
});

describe("wishPrice and wishTotal", () => {
  const none = { priceCents: null, priceMaxCents: null, options: [] };

  it("prefers the chosen option, then the own price, then the open options", () => {
    const options = [
      { priceCents: 500, verdict: "rejected" as const },
      { priceCents: 900, verdict: "chosen" as const },
      { priceCents: 700, verdict: "open" as const },
    ];
    expect(wishPrice({ ...none, priceCents: 100, options })).toEqual({ min: 900, max: 900 });
    expect(wishPrice({ ...none, priceCents: 100, priceMaxCents: 300, options: [] })).toEqual({ min: 100, max: 300 });
    expect(wishPrice({ ...none, options: [options[0], options[2]] })).toEqual({ min: 700, max: 700 });
    expect(wishPrice(none)).toBeNull();
  });

  it("totals ranges and counts unpriced wishes", () => {
    const total = wishTotal([{ ...none, priceCents: 1000, priceMaxCents: 2000 }, { ...none, priceCents: 500 }, none]);
    expect(total).toEqual({ min: 1500, max: 2500, unpriced: 1 });
  });
});

describe("schedules", () => {
  it("maps dates to weekdays", () => {
    expect(weekdayOf("2026-01-05")).toBe("mon");
    expect(weekdayOf("2026-01-11")).toBe("sun");
  });

  it("decides what is due", () => {
    expect(isDueOn("always", "2026-01-05")).toBe(true);
    expect(isDueOn("daily", "2026-01-05")).toBe(true);
    expect(isDueOn("mon", "2026-01-05")).toBe(true);
    expect(isDueOn("tue", "2026-01-05")).toBe(false);
  });

  it("uses an empty day for always sections", () => {
    const now = new Date("2026-01-05T10:00:00Z");
    expect(checkDay("always", now)).toBe("");
    expect(checkDay("daily", now)).toBe("2026-01-05");
  });

  it("computes progress over the sections that are due", () => {
    const now = new Date("2026-01-05T10:00:00Z");
    const groups = [
      { id: "g1", schedule: "daily" as const },
      { id: "g2", schedule: "tue" as const },
    ];
    const items = [
      { id: "a", groupId: null },
      { id: "b", groupId: "g1" },
      { id: "c", groupId: "g2" },
    ];
    const checks = [
      { itemId: "a", day: "" },
      { itemId: "b", day: "2026-01-04" },
      { itemId: "c", day: "2026-01-05" },
    ];
    expect(runProgress(items, groups, checks, now)).toEqual({ done: 1, total: 2 });
    expect(runProgress(items, groups, [...checks, { itemId: "b", day: "2026-01-05" }], now)).toEqual({
      done: 2,
      total: 2,
    });
  });
});

describe("buildRunSnapshot", () => {
  const group = (id: string, schedule: GroupSchedule, position: number) => ({ id, name: id, schedule, position });
  const item = (id: string, groupId: string | null, position: number) => ({ id, groupId, title: id, position });
  const wednesday = new Date("2026-01-07T12:00:00Z");

  it("leaves out unchecked items that were not due, and keeps checked ones", () => {
    const groups = [group("fri", "fri", 2), group("wed", "wed", 1)];
    const items = [item("a", "wed", 1), item("b", "fri", 1), item("c", "fri", 2), item("d", null, 1)];
    expect(buildRunSnapshot(groups, items, [{ itemId: "a" }, { itemId: "c" }], wednesday)).toEqual([
      { name: null, items: [{ title: "d", checked: false }] },
      { name: "wed", items: [{ title: "a", checked: true }] },
      { name: "fri", items: [{ title: "c", checked: true }] },
    ]);
  });

  it("orders items on the same position by id, like the list itself", () => {
    const titles = (items: ReturnType<typeof item>[]) =>
      buildRunSnapshot([], items, [], wednesday).flatMap((entry) => entry.items.map(({ title }) => title));
    const rows = [item("b", null, 1), item("c", null, 0), item("a", null, 1)];
    expect(titles(rows)).toEqual(["c", "a", "b"]);
    expect(titles([...rows].reverse())).toEqual(["c", "a", "b"]);
  });

  it("puts items of a removed group with the loose ones", () => {
    expect(buildRunSnapshot([], [item("a", "gone", 1)], [], wednesday)).toEqual([
      { name: null, items: [{ title: "a", checked: false }] },
    ]);
  });
});
