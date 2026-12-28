import { describe, expect, test } from "bun:test";
import type { PhotoAsset } from "@backend/types/photos";
import { eventDays } from "./event-days";

const asset = (id: string, takenAt: string, place?: string) =>
  ({ id, takenAt, place: place ? { id: place, name: place } : null }) as PhotoAsset;

describe("eventDays", () => {
  test("orders by time and groups per day with its places", () => {
    const { ordered, days } = eventDays([
      asset("c", "2026-07-14T09:00:00", "Rome"),
      asset("b", "2026-07-13T15:00:00", "Rome"),
      asset("a", "2026-07-13T10:00:00", "Rome"),
    ]);
    expect(ordered.map((item) => item.id)).toEqual(["a", "b", "c"]);
    expect(days.map((day) => [day.date, day.places, day.assets.length])).toEqual([
      ["2026-07-13", ["Rome"], 2],
      ["2026-07-14", ["Rome"], 1],
    ]);
  });
});
