import { describe, expect, it } from "bun:test";
import { yearRange } from "./year-range";

const records = (firstRecordYear: number, lastRecordYear: number) => ({ firstRecordYear, lastRecordYear });

describe("yearRange", () => {
  it("stops at the current year while the next one is empty", () => {
    expect(yearRange(records(2024, 2026), 2026, 2026)).toEqual({ first: 2024, last: 2026 });
    expect(yearRange(records(2024, 2025), 2025, 2026)).toEqual({ first: 2024, last: 2026 });
  });

  it("goes on to a year in the future once there is something in it", () => {
    expect(yearRange(records(2024, 2027), 2026, 2026).last).toBe(2027);
  });

  it("always has the year that is in view", () => {
    expect(yearRange(records(2024, 2026), 2027, 2026)).toEqual({ first: 2024, last: 2027 });
    expect(yearRange(records(2024, 2026), 2021, 2026)).toEqual({ first: 2021, last: 2026 });
  });
});
