import { describe, expect, it } from "bun:test";
import type { FinanceActivity, FinanceSnapshot } from "@backend/types/finance";
import { activityScope, historyNotice, latestDataDate, missingBalanceAccounts } from "./finance-overview-notices";

const account = (id: number, balanceCents: number | null, lastDate: string | null) => ({
  id,
  name: `Rekening ${id}`,
  bank: null,
  type: "current" as const,
  openingDate: "2025-01-01",
  archived: false,
  balanceCents,
  lastDate,
});

const snapshot = (accounts: ReturnType<typeof account>[]): FinanceSnapshot => ({
  date: "2026-12-09",
  totalCents: null,
  savingsCents: 0,
  complete: accounts.every((entry) => entry.balanceCents !== null),
  mixedDates: false,
  known: accounts.filter((entry) => entry.balanceCents !== null).length,
  expected: accounts.length,
  accounts,
});

const activity = (transactionCount: number, lastDate = "2026-12-01"): FinanceActivity => ({
  incomeCents: 0,
  spendingCents: 0,
  netCents: 0,
  transactionCount,
  excludedCount: 2,
  coverage: transactionCount ? [{ accountId: 1, firstDate: "2026-11-01", lastDate }] : [],
  accounts: [],
});

describe("Overview notices", () => {
  it("finds the latest balance or transaction date", () => {
    const end = snapshot([account(1, 100, "2026-11-20"), account(2, null, null)]);
    expect(latestDataDate(end)).toBe("2026-11-20");
    expect(latestDataDate(end, activity(3, "2026-12-04"))).toBe("2026-12-04");
    expect(latestDataDate(snapshot([account(1, null, null)]))).toBeNull();
  });
  it("names the accounts that lack a balance", () => {
    expect(missingBalanceAccounts(snapshot([account(1, 100, "2026-11-20"), account(2, null, null)]))).toEqual(["Rekening 2"]);
    expect(missingBalanceAccounts(snapshot([account(1, -100, "2026-11-20")]))).toEqual([]);
  });
  it("flags missing or too little history", () => {
    const observations = [
      { id: 1, accountId: 1, date: "2026-11-01", balanceCents: 1 },
      { id: 2, accountId: 1, date: "2026-11-02", balanceCents: 2 },
      { id: 3, accountId: 2, date: "2026-11-03", balanceCents: 3 },
    ];
    expect(historyNotice(false, observations, [1], "2026-12-09")).toBe("none");
    expect(historyNotice(true, observations, [1], "2026-12-09")).toBeNull();
    expect(historyNotice(true, observations, [1], "2026-11-01")).toBe("insufficient");
    expect(historyNotice(true, observations, [2], "2026-12-09")).toBe("insufficient");
  });
  it("treats a period without transactions as unknown", () => {
    expect(activityScope({ activity: activity(0) })).toBeNull();
    expect(activityScope({})).toBeNull();
    expect(activityScope({ activity: activity(5) })).toEqual({ count: 5, excluded: 2 });
  });
});
