import { describe, expect, test } from "bun:test";
import { eventTitle } from "./titles";

const source = (startAt: string, endAt: string, places: string[] = ["Utrecht"], title = "") => ({
  title,
  startAt,
  endAt,
  places,
});

describe("eventTitle", () => {
  test("keeps a given title", () => {
    expect(eventTitle(source("2026-07-13T10:00:00", "2026-07-24T10:00:00", ["Rome"], " Zomer "))).toBe("Zomer");
  });

  test("composes a single day from the time", () => {
    expect(eventTitle(source("2026-10-10T19:00:00", "2026-10-10T23:00:00"))).toBe("Avond in Utrecht");
    expect(eventTitle(source("2026-10-10T11:00:00", "2026-10-10T15:00:00"))).toBe("Dag in Utrecht");
  });

  test("adds the moment of day to a suggestion that only has a place name", () => {
    const evening = source("2026-10-10T19:00:00", "2026-10-10T23:00:00", ["Utrecht"], "Utrecht");
    expect(eventTitle({ ...evening, status: "suggested" })).toBe("Avond in Utrecht");
    expect(eventTitle({ ...evening, status: "confirmed" })).toBe("Utrecht");
  });

  test("recognises a weekend and a trip", () => {
    expect(eventTitle(source("2026-09-05T10:00:00", "2026-09-06T18:00:00", ["Sneek"]))).toBe("Weekend in Sneek");
    expect(eventTitle(source("2026-07-13T10:00:00", "2026-07-24T10:00:00", ["Rome"]))).toBe("Reis naar Rome");
  });

  test("accepts reversed bounds", () => {
    expect(eventTitle(source("2026-07-24T10:00:00", "2026-07-13T10:00:00", ["Rome"]))).toBe("Reis naar Rome");
  });

  test("falls back to the date without a place", () => {
    expect(eventTitle(source("2026-10-10T11:00:00", "2026-10-10T15:00:00", []))).toBe("Moment van 10 oktober");
    expect(eventTitle(source("2026-10-10T11:00:00", "2026-10-12T15:00:00", []))).toBe("3 dagen vanaf 10 oktober");
  });
});
