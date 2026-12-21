import { describe, expect, it } from "bun:test";
import { amsterdamDay, habitStats, shiftDay } from "./habit-stats";
import { makeItem } from "./test-items";

const now = Date.parse("2026-06-10T10:00:00Z");
const yesNo = makeItem("habit", { name: "Wandelen", kind: "yesNo", unit: "", dailyTarget: null }, { createdAt: Date.parse("2026-01-01T10:00:00Z") });
const water = (target: number | null) =>
  makeItem("habit", { name: "Water", kind: "number", unit: "l", dailyTarget: target }, { createdAt: Date.parse("2026-01-01T10:00:00Z") });
const checkin = (habitId: string, date: string, value = 1, meta = {}) => makeItem("checkin", { habitId, date, value }, meta);
const ticks = (dates: string[]) => dates.map((d) => checkin(yesNo.id, d));

describe("amsterdam days", () => {
  it("uses the Amsterdam calendar day, also around midnight and DST", () => {
    expect(amsterdamDay(Date.parse("2026-06-09T22:30:00Z"))).toBe("2026-06-10");
    expect(amsterdamDay(Date.parse("2026-06-09T21:30:00Z"))).toBe("2026-06-09");
    expect(amsterdamDay(Date.parse("2026-01-10T23:30:00Z"))).toBe("2026-01-11");
  });
  it("shifts days across month, year and DST changes", () => {
    expect(shiftDay("2026-03-01", -1)).toBe("2026-02-28");
    expect(shiftDay("2026-01-01", -1)).toBe("2025-12-31");
    expect(shiftDay("2026-03-28", 2)).toBe("2026-03-30");
  });
});

describe("habitStats yes/no", () => {
  it("returns 30 days ending today", () => {
    const s = habitStats(yesNo, [], now);
    expect(s.days).toHaveLength(30);
    expect(s.days[29]?.date).toBe("2026-06-10");
    expect(s.days[0]?.date).toBe("2026-05-12");
    expect(s.currentStreak).toBe(0);
    expect(s.rate).toBe(0);
    expect(s.average).toBeNull();
  });
  it("counts the streak including today", () => {
    const s = habitStats(yesNo, ticks(["2026-06-10", "2026-06-09", "2026-06-08", "2026-06-05"]), now);
    expect(s.currentStreak).toBe(3);
    expect(s.longestStreak).toBe(3);
  });
  it("does not break the streak while today is still open", () => {
    const s = habitStats(yesNo, ticks(["2026-06-09", "2026-06-08"]), now);
    expect(s.currentStreak).toBe(2);
  });
  it("breaks the streak after a missed yesterday", () => {
    const s = habitStats(yesNo, ticks(["2026-06-10", "2026-06-08", "2026-06-07"]), now);
    expect(s.currentStreak).toBe(1);
    expect(s.longestStreak).toBe(2);
  });
  it("finds a longest streak older than the window", () => {
    const old = ["2026-02-01", "2026-02-02", "2026-02-03", "2026-02-04"];
    const s = habitStats(yesNo, [...ticks(old), ...ticks(["2026-06-10"])], now);
    expect(s.longestStreak).toBe(4);
    expect(s.currentStreak).toBe(1);
    expect(s.completed).toBe(1);
  });
  it("treats several check-ins on one day as one day", () => {
    const s = habitStats(yesNo, ticks(["2026-06-10", "2026-06-10", "2026-06-09"]), now);
    expect(s.currentStreak).toBe(2);
    expect(s.completed).toBe(2);
  });
  it("ignores deleted and archived check-ins and other habits", () => {
    const items = [
      checkin(yesNo.id, "2026-06-10", 1, { deletedAt: now }),
      checkin(yesNo.id, "2026-06-09", 1, { archivedAt: now }),
      checkin("other", "2026-06-08"),
    ];
    const s = habitStats(yesNo, items, now);
    expect(s.completed).toBe(0);
    expect(s.currentStreak).toBe(0);
  });
  it("computes the rate over the window", () => {
    const dates = Array.from({ length: 15 }, (_, i) => shiftDay("2026-06-10", -i));
    expect(habitStats(yesNo, ticks(dates), now).rate).toBe(50);
  });
  it("only counts days since the habit started in the rate", () => {
    const young = makeItem("habit", { name: "Nieuw", kind: "yesNo", unit: "", dailyTarget: null }, { createdAt: Date.parse("2026-06-07T10:00:00Z") });
    const s = habitStats(young, [checkin(young.id, "2026-06-09"), checkin(young.id, "2026-06-10")], now);
    expect(s.tracked).toBe(4);
    expect(s.rate).toBe(50);
    expect(s.days[0]?.beforeStart).toBe(true);
  });
  it("ignores future check-ins for streaks", () => {
    expect(habitStats(yesNo, ticks(["2026-06-11", "2026-06-12"]), now).longestStreak).toBe(0);
  });
});

describe("habitStats number", () => {
  it("sums values per day, with total and average over logged days", () => {
    const h = water(null);
    const s = habitStats(h, [checkin(h.id, "2026-06-10", 1.5), checkin(h.id, "2026-06-10", 0.5), checkin(h.id, "2026-06-08", 1)], now);
    expect(s.total).toBe(3);
    expect(s.loggedDays).toBe(2);
    expect(s.average).toBe(1.5);
    expect(s.days[29]?.value).toBe(2);
  });
  it("without a target any value above zero is done; zero is not", () => {
    const h = water(null);
    const s = habitStats(h, [checkin(h.id, "2026-06-10", 0.2), checkin(h.id, "2026-06-09", 0)], now);
    expect(s.completed).toBe(1);
    expect(s.currentStreak).toBe(1);
    expect(s.loggedDays).toBe(1);
  });
  it("with a target only reaching it is done, and the streak follows", () => {
    const h = water(2);
    const items = [checkin(h.id, "2026-06-10", 2), checkin(h.id, "2026-06-09", 1), checkin(h.id, "2026-06-08", 2.5), checkin(h.id, "2026-06-07", 2)];
    const s = habitStats(h, items, now);
    expect(s.currentStreak).toBe(1);
    expect(s.longestStreak).toBe(2);
    expect(s.completed).toBe(3);
    expect(s.total).toBe(7.5);
  });
  it("adds several check-ins towards the target", () => {
    const h = water(2);
    expect(habitStats(h, [checkin(h.id, "2026-06-10", 1), checkin(h.id, "2026-06-10", 1)], now).completed).toBe(1);
  });
});
