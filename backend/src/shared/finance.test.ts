import { describe, expect, it } from "bun:test";
import {
  FINANCE_CUSTOM_PERIOD_MIN_DAYS,
  financeCounterpartyName,
  financePeriodDays,
  isFinanceCustomPeriodLongEnough,
} from "./finance";

describe("financeCounterpartyName", () => {
  it("trims, collapses whitespace and lowercases", () => {
    expect(financeCounterpartyName("  Sample   SHOP \t B.V. ")).toBe("sample shop b.v.");
    expect(financeCounterpartyName("Sample\nshop")).toBe(financeCounterpartyName("sample shop"));
    expect(financeCounterpartyName("   ")).toBe("");
  });
});

describe("custom finance periods", () => {
  it("counts days inclusively across month, year and leap-day boundaries", () => {
    expect(financePeriodDays("2025-02-10", "2025-02-10")).toBe(1);
    expect(financePeriodDays("2025-02-10", "2025-02-16")).toBe(7);
    expect(financePeriodDays("2024-02-26", "2024-03-03")).toBe(7);
    expect(financePeriodDays("2025-02-26", "2025-03-03")).toBe(6);
    expect(financePeriodDays("2024-12-29", "2025-01-04")).toBe(7);
    expect(financePeriodDays("2025-03-28", "2025-04-03")).toBe(7);
  });
  it("requires at least the minimum number of days, both ends included", () => {
    expect(FINANCE_CUSTOM_PERIOD_MIN_DAYS).toBe(7);
    expect(isFinanceCustomPeriodLongEnough("2025-02-10", "2025-02-15")).toBe(false);
    expect(isFinanceCustomPeriodLongEnough("2025-02-10", "2025-02-16")).toBe(true);
    expect(isFinanceCustomPeriodLongEnough("2025-02-16", "2025-02-10")).toBe(false);
  });
});
