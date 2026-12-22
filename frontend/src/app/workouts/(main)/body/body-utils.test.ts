import { describe, expect, test } from "bun:test";
import { formatMeasurementDate } from "./body-utils";

describe("formatMeasurementDate", () => {
  test("writes calendar dates in Dutch", () => {
    expect(formatMeasurementDate("2026-08-05")).toBe("5 aug 2026");
  });

  test("can leave out the year", () => {
    expect(formatMeasurementDate("2026-12-31", false)).toBe("31 dec");
  });
});
