import { describe, expect, it } from "bun:test";
import { checkinFor, dailyToTry, dayHabits, habitData, journalData, parseHabitValue, todayEntries } from "./day-helpers";
import { dayKey } from "./timeline-helpers";
import { entry, makeItem } from "./test-items";

const DAY = 86_400_000;
const now = new Date(2026, 5, 10, 12).getTime();

describe("day view helpers", () => {
  it("takes only today's visible entries in order", () => {
    const late = entry("b", { createdAt: now + 1000 });
    const early = entry("a", { createdAt: now });
    const gone = entry("x", { createdAt: now, deletedAt: now });
    expect(todayEntries([late, entry("gisteren", { createdAt: now - DAY }), gone, early], now).map((e) => e.data.text)).toEqual(["a", "b"]);
  });

  it("finds the checkin of a habit on a date and ignores removed ones", () => {
    const habit = makeItem("habit", { name: "Water", kind: "yesNo", unit: "", dailyTarget: null });
    const today = dayKey(now);
    const ticked = makeItem("checkin", { habitId: habit.id, date: today, value: 1 });
    const removed = makeItem("checkin", { habitId: habit.id, date: "2026-06-09", value: 1 }, { deletedAt: 5 });
    expect(checkinFor([ticked, removed], habit.id, today)?.id).toBe(ticked.id);
    expect(checkinFor([ticked, removed], habit.id, "2026-06-09")).toBeNull();
    expect(dayHabits([habit, ticked]).map((h) => h.id)).toEqual([habit.id]);
  });

  it("builds habit and journal data", () => {
    expect(habitData(" Lezen ", "number", " min ")).toEqual({ name: "Lezen", kind: "number", unit: "min", dailyTarget: null });
    expect(habitData("Ja", "yesNo", "min").unit).toBe("");
    expect(journalData(" dag ")).toMatchObject({ text: "dag", journal: true, home: null });
  });

  it("parses habit values", () => {
    expect(parseHabitValue("2,5")).toBe(2.5);
    expect(parseHabitValue("")).toBeNull();
    expect(parseHabitValue("-1")).toBeNull();
    expect(parseHabitValue("abc")).toBeNull();
  });

  it("picks two open to-try items, stable within a day", () => {
    const l = makeItem("list", { name: "p", kind: "toTry" });
    const mk = (text: string, doneAt: number | null = null) =>
      makeItem("listItem", { text, listId: l.id, attachment: null, forWhom: null, projectId: null, doneAt, sourceEntryId: null });
    const items = [l, mk("a"), mk("b"), mk("c"), mk("d"), mk("klaar", 1)];
    const first = dailyToTry(items, now).map((i) => i.id);
    expect(first).toHaveLength(2);
    expect(dailyToTry([...items].reverse(), now + 1000).map((i) => i.id)).toEqual(first);
    expect(dailyToTry(items, now).some((i) => i.data.text === "klaar")).toBe(false);
    expect(dailyToTry([l, mk("alleen")], now)).toHaveLength(1);
  });
});
