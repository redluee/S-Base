import { describe, expect, it } from "bun:test";
import {
  addMonths,
  customRangeError,
  earliestFinanceDate,
  initialPeriodSelection,
  periodLabel,
  periodQuery,
  stepBounds,
  stepPeriod,
  type FinancePeriodSelection,
} from "./finance-period";

const today = "2026-12-09";
const base = initialPeriodSelection(today);

describe("Finance period selection", () => {
  it("starts on the current month with a custom window from five months back to today", () => {
    expect(base).toEqual({ period: "month", date: "2026-12-01", from: "2026-07-01", to: today });
  });
  it("adds months across year boundaries", () => {
    expect(addMonths("2026-01", -1)).toBe("2025-12");
    expect(addMonths("2025-12", 1)).toBe("2026-01");
    expect(addMonths("2026-07", -19)).toBe("2024-12");
  });
  it("maps every mode to a dashboard query", () => {
    expect(periodQuery(base, today)).toEqual({ period: "month", date: "2026-12-09" });
    expect(periodQuery({ ...base, date: "2026-02-01" }, today)).toEqual({ period: "month", date: "2026-02-28" });
    expect(periodQuery({ ...base, period: "year", date: "2025-01-01" }, today)).toEqual({ period: "year", date: "2025-12-31" });
    expect(periodQuery({ ...base, period: "all" }, today)).toEqual({ period: "all", date: today });
    expect(periodQuery({ ...base, period: "custom", from: "2025-11-03", to: "2026-03-17" }, today))
      .toEqual({ period: "custom", date: "2026-03-17", start: "2025-11-03" });
    expect(periodQuery({ ...base, period: "custom" }, today)).toEqual({ period: "custom", date: today, start: "2026-07-01" });
    expect(periodQuery({ ...base, period: "custom", from: "2026-12-01", to: "2026-12-31" }, today))
      .toEqual({ period: "custom", date: today, start: "2026-12-01" });
  });
  it("steps months and years within the data bounds", () => {
    const month: FinancePeriodSelection = { ...base, date: "2023-01-01" };
    expect(stepBounds(month, today, "2023-01-15")).toEqual({ prev: false, next: true });
    expect(stepBounds(base, today, "2023-01-15")).toEqual({ prev: true, next: false });
    expect(stepPeriod(month, -1).date).toBe("2022-12-01");
    const year: FinancePeriodSelection = { ...base, period: "year", date: "2026-01-01" };
    expect(stepBounds(year, today, "2023-05-01")).toEqual({ prev: true, next: false });
    expect(stepPeriod(year, -1).date).toBe("2025-01-01");
    expect(stepBounds({ ...base, period: "all" }, today, "2020-01-01")).toEqual({ prev: false, next: false });
  });
  it("finds the earliest known date", () => {
    expect(earliestFinanceDate({ accounts: [{ openingDate: "2024-02-01" }], observations: [{ date: "2023-06-30" }] }, today)).toBe("2023-06-30");
    expect(earliestFinanceDate({ accounts: [], observations: [] }, today)).toBe(today);
  });
  it("labels periods in Dutch", () => {
    expect(periodLabel(base, "2023-01-01", "vandaag")).toBe("december 2026");
    expect(periodLabel({ ...base, period: "year" }, "2023-01-01", "vandaag")).toBe("2026");
    expect(periodLabel({ ...base, period: "all" }, "2023-01-04", "vandaag")).toBe("jan 2023 – vandaag");
    expect(periodLabel({ ...base, period: "custom" }, "2023-01-01", "vandaag")).toBe("1 jul – 9 dec 2026");
    expect(periodLabel({ ...base, period: "custom", from: "2026-10-03", to: "2026-10-09" }, "2023-01-01", "vandaag")).toBe("3 – 9 okt 2026");
  });
});

describe("Custom period validation", () => {
  it("accepts any range of at least seven inclusive days up to today", () => {
    expect(customRangeError("2026-12-03", "2026-12-09", today)).toBeNull();
    expect(customRangeError("2020-02-29", "2026-01-15", today)).toBeNull();
    expect(customRangeError("2026-02-24", "2026-03-02", today)).toBeNull();
  });
  it("rejects short, reversed, future and incomplete ranges", () => {
    expect(customRangeError("2026-12-04", "2026-12-09", today)).toBe("finance.customPeriodTooShort");
    expect(customRangeError("2026-12-09", "2026-12-09", today)).toBe("finance.customPeriodTooShort");
    expect(customRangeError("2026-12-09", "2026-11-01", today)).toBe("finance.range.reversed");
    expect(customRangeError("2026-11-01", "2026-12-10", today)).toBe("finance.range.future");
    expect(customRangeError("", "2026-12-09", today)).toBe("finance.range.invalid");
    expect(customRangeError("2026-02-30", "2026-12-09", today)).toBe("finance.range.invalid");
  });
});
