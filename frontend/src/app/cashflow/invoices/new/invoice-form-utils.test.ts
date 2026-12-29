import { describe, expect, it } from "bun:test";
import { toDate, toTs } from "./invoice-form-utils";

describe("invoice form dates", () => {
  it("round-trips a calendar date through its stored timestamp", () => {
    expect(toDate(toTs("2026-03-29"))).toBe("2026-03-29");
  });

  it("shows a moment just after midnight on the day it was here", () => {
    expect(toDate(Date.parse("2026-12-31T23:30:00Z"))).toBe("2027-01-01");
    expect(toDate(Date.parse("2026-07-01T22:15:00Z"))).toBe("2026-07-02");
  });
});
