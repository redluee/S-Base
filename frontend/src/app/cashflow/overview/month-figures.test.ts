import { describe, expect, it } from "bun:test";
import type { CashflowDashboardStats } from "@/lib/api";
import { axisTicks, monthFigures, monthToShow } from "./month-figures";

const stats: CashflowDashboardStats = {
  monthlyIncome: [{ month: "2026-03", paid: 1200, open: 300, draft: 100, expected: 400 }],
  monthlyExpenses: [{ month: "2026-05", total: 80, count: 2 }],
  statusTotals: [],
  open: { total: 300, count: 1, overdueCount: 0 },
  totalPaid12m: 1200,
  totalPlanned: 100,
  plannedCount: 1,
  hasVat: false,
  totalExpenses12m: 80,
  netProfit12m: 1120,
  firstRecordYear: 2026,
  lastRecordYear: 2026,
};

describe("monthFigures", () => {
  it("gives all twelve months, also the empty ones", () => {
    const months = monthFigures(2026, stats);
    expect(months).toHaveLength(12);
    expect(months[2]).toEqual({ month: "2026-03", income: 1200, open: 300, planned: 100, expenses: 0 });
    expect(months[4]).toEqual({ month: "2026-05", income: 0, open: 0, planned: 0, expenses: 80 });
  });
});

describe("axisTicks", () => {
  it("covers the highest value in round steps", () => {
    expect(axisTicks(3712)).toEqual([0, 1000, 2000, 3000, 4000]);
    expect(axisTicks(180)).toEqual([0, 50, 100, 150, 200]);
    expect(axisTicks(0)).toEqual([0]);
  });

  it("uses whole steps for small amounts, because the axis shows no cents", () => {
    for (const highest of [0.4, 1, 3, 9, 11]) expect(axisTicks(highest).every(Number.isInteger)).toBe(true);
  });

  it("never leaves a value above the axis", () => {
    for (const highest of [0.4, 1, 7, 9, 99, 101, 2500, 12_345, 987_654]) {
      const ticks = axisTicks(highest);
      expect(ticks[ticks.length - 1]).toBeGreaterThanOrEqual(highest);
      expect(ticks.length).toBeLessThanOrEqual(6);
    }
  });
});

describe("monthToShow", () => {
  it("starts at the first planned month of a year to come", () => {
    const months = monthFigures(2027, {
      ...stats,
      monthlyExpenses: [],
      monthlyIncome: ["2027-02", "2027-05"].map((month) => ({ month, paid: 0, open: 0, draft: 100, expected: 100 })),
    });
    expect(monthToShow(months, "2026-12")).toBe(1);
  });

  it("starts at the current month, and in another year at the last month with money", () => {
    const months = monthFigures(2026, stats);
    expect(monthToShow(months, "2026-11")).toBe(10);
    expect(monthToShow(months, "2027-01")).toBe(4);
    expect(monthToShow(monthFigures(2024, stats), "2027-01")).toBe(0);
  });
});
