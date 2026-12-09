import { describe, expect, it } from "bun:test";
import type { FinanceAccount, FinanceDashboard, FinanceData, FinanceSnapshot } from "@backend/types/finance";
import { financeAccountCards, financeAccountSeries, financeAccountsTotal, isCurrentMonthReport } from "./finance-accounts";

const account = (id: number, archived = false): FinanceAccount => ({
  id,
  name: `Sample ${id}`,
  bank: null,
  type: "current",
  openingDate: "2026-01-01",
  archived,
});
const data: FinanceData = {
  monthlyBudgetCents: null,
  accounts: [account(1, true), account(2), account(3)],
  observations: [
    { id: 1, accountId: 1, date: "2026-11-01", balanceCents: 500 },
    { id: 2, accountId: 2, date: "2026-11-01", balanceCents: 1000 },
    { id: 3, accountId: 2, date: "2026-12-01", balanceCents: 1200 },
    { id: 4, accountId: 2, date: "2026-12-31", balanceCents: 9999 },
  ],
  today: "2026-12-09",
};
const snapshot = (totalCents: number | null, balances: [number, number][]): FinanceSnapshot => ({
  date: "2026-12-09",
  totalCents,
  savingsCents: null,
  complete: true,
  mixedDates: false,
  known: balances.length,
  expected: balances.length,
  accounts: balances.map(([id, balanceCents]) => ({ ...account(id), balanceCents, lastDate: "2026-12-01" })),
});
const month = {
  startDate: "2026-12-01",
  endDate: "2026-12-09",
  end: snapshot(4000, [[2, 1500]]),
  activity: {
    incomeCents: 300,
    spendingCents: 100,
    netCents: 200,
    transactionCount: 3,
    excludedCount: 1,
    coverage: [],
    accounts: [{ accountId: 2, incomeCents: 300, spendingCents: 100 }],
  },
} as unknown as FinanceDashboard;

describe("Finance account cards", () => {
  it("recognises a report for the current month up to today", () => {
    expect(isCurrentMonthReport(month, "2026-12-09")).toBe(true);
    expect(isCurrentMonthReport(month, "2026-12-10")).toBe(false);
    expect(isCurrentMonthReport({ ...month, startDate: "2026-01-01" }, "2026-12-09")).toBe(false);
    expect(isCurrentMonthReport(null, "2026-12-09")).toBe(false);
  });
  it("keeps archived accounts last and falls back to the last observation up to today", () => {
    const cards = financeAccountCards(data, null);
    expect(cards.map((card) => card.account.id)).toEqual([2, 3, 1]);
    expect(cards.map((card) => card.balanceCents)).toEqual([1200, null, 500]);
    expect(cards[0].incomeCents).toBeNull();
    expect(financeAccountsTotal(cards, null)).toBe(1700);
    expect(financeAccountsTotal(financeAccountCards({ ...data, observations: [] }, null), null)).toBeNull();
  });
  it("uses the report's balances, dates, total and per-account monthly flows", () => {
    const cards = financeAccountCards(data, month);
    expect(cards.map((card) => [card.balanceCents, card.lastDate, card.incomeCents, card.spendingCents])).toEqual([
      [1500, "2026-12-01", 300, 100],
      [null, null, 0, 0],
      [500, "2026-11-01", 0, 0],
    ]);
    expect(cards.every((card) => card.tracked)).toBe(true);
    expect(financeAccountsTotal(cards, month)).toBe(4000);
  });
  it("adds inferred accounts from the report before archived ones, marked untracked", () => {
    const inferred = { ...account(-7), name: "1", type: "untracked" as const, inferred: true, balanceCents: -250, lastDate: "2026-12-05" };
    const withInferred = { ...month, end: { ...month.end, accounts: [...month.end.accounts, inferred] } } as FinanceDashboard;
    const cards = financeAccountCards(data, withInferred);
    expect(cards.map((card) => [card.account.id, card.tracked])).toEqual([
      [2, true],
      [3, true],
      [-7, false],
      [1, true],
    ]);
    expect(cards[2].balanceCents).toBe(-250);
    expect(cards[2].lastDate).toBe("2026-12-05");
    expect("lastDate" in cards[2].account).toBe(false);
  });
  it("builds a daily series per account from the first known day, carrying gaps forward", () => {
    const day = (date: string, balance: number | null): FinanceSnapshot => ({
      ...snapshot(null, []),
      date,
      accounts: [{ ...account(2), balanceCents: balance, lastDate: null }],
    });
    const history = [day("2026-12-01", null), day("2026-12-02", 100), day("2026-12-03", null), day("2026-12-04", -40)];
    expect(financeAccountSeries(history, 2)).toEqual([
      { date: "2026-12-02", value: 100 },
      { date: "2026-12-03", value: 100 },
      { date: "2026-12-04", value: -40 },
    ]);
    expect(financeAccountSeries(history.slice(0, 2), 2)).toBeNull();
    expect(financeAccountSeries(history, 9)).toBeNull();
  });
});
