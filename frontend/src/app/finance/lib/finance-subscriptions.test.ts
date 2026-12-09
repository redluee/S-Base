import { describe, expect, it } from "bun:test";
import type { FinanceTransaction, FinanceTransactionPage } from "@backend/types/finance";
import {
  lastPaymentsPage,
  loadLatestPayments,
  loadOlderPayments,
  newestPaymentsFirst,
  orderSubscriptions,
  paymentDateAfter,
  subscriptionCounts,
  upcomingPayments,
} from "./finance-subscriptions";

describe("paymentDateAfter", () => {
  it("steps fixed day counts", () => {
    expect(paymentDateAfter("2026-12-01", "weekly", 1)).toBe("2026-12-08");
    expect(paymentDateAfter("2026-12-25", "fortnightly", 1)).toBe("2027-01-08");
    expect(paymentDateAfter("2026-02-01", "fourWeekly", 2)).toBe("2026-03-29");
  });

  it("keeps the day of month and clamps to the month end without drifting", () => {
    expect(paymentDateAfter("2026-01-31", "monthly", 1)).toBe("2026-02-28");
    expect(paymentDateAfter("2026-01-31", "monthly", 2)).toBe("2026-03-31");
    expect(paymentDateAfter("2026-11-30", "quarterly", 1)).toBe("2027-02-28");
    expect(paymentDateAfter("2024-02-29", "yearly", 1)).toBe("2025-02-28");
    expect(paymentDateAfter("2024-02-29", "yearly", 4)).toBe("2028-02-29");
  });
});

describe("upcomingPayments", () => {
  it("returns the next dates strictly after today", () => {
    expect(upcomingPayments({ cadence: "monthly", lastDate: "2026-12-09" }, "2026-12-09")).toEqual([
      "2027-01-09",
      "2027-02-09",
      "2027-03-09",
    ]);
    expect(upcomingPayments({ cadence: "monthly", lastDate: "2026-11-15" }, "2026-12-09", 2)).toEqual([
      "2026-12-15",
      "2027-01-15",
    ]);
  });

  it("skips missed periods when the last payment is old", () => {
    expect(upcomingPayments({ cadence: "weekly", lastDate: "2026-11-02" }, "2026-12-09", 1)).toEqual(["2026-12-14"]);
  });

  it("has no schedule for irregular payments", () => {
    expect(upcomingPayments({ cadence: "irregular", lastDate: "2026-11-02" }, "2026-12-09")).toEqual([]);
  });
});

describe("list helpers", () => {
  const entries = [
    { id: "a", name: "A", active: false },
    { id: "b", name: "B", active: true },
    { id: "c", name: "C", active: false },
    { id: "d", name: "D", active: true },
  ];

  it("orders active first and counts", () => {
    expect(orderSubscriptions(entries).map((entry) => entry.id)).toEqual(["b", "d", "a", "c"]);
    expect(subscriptionCounts(entries)).toEqual({ active: 2, inactive: 2 });
  });

  it("finds the page with the latest payments", () => {
    expect(lastPaymentsPage(0)).toBe(1);
    expect(lastPaymentsPage(50)).toBe(1);
    expect(lastPaymentsPage(51)).toBe(2);
  });
});

function payment(id: number, date: string): FinanceTransaction {
  return { id, date } as FinanceTransaction;
}

/** Fake API: `count` payments oldest first, one per day, 50 per page; records requested pages. */
function api(count: number) {
  const all = Array.from({ length: count }, (_, index) => payment(index + 1, `2026-${String(1 + Math.floor(index / 28)).padStart(2, "0")}-${String(1 + (index % 28)).padStart(2, "0")}`));
  const requested: number[] = [];
  const load = async (page: number): Promise<FinanceTransactionPage> => {
    requested.push(page);
    return { entries: all.slice((page - 1) * 50, page * 50), total: all.length, page, pageSize: 50 };
  };
  return { load, requested };
}

describe("payment history", () => {
  it("sorts newest first and drops duplicates", () => {
    const rows = newestPaymentsFirst([payment(1, "2026-01-01"), payment(2, "2026-02-01")], [payment(2, "2026-02-01"), payment(3, "2026-02-01")]);
    expect(rows.map((row) => row.id)).toEqual([3, 2, 1]);
  });

  it("starts at the last page and tops up a short one", async () => {
    const { load, requested } = api(120);
    const history = await loadLatestPayments(load, 120);
    expect(requested).toEqual([3]);
    expect(history.rows.map((row) => row.id).slice(0, 2)).toEqual([120, 119]);
    expect(history).toMatchObject({ page: 3, total: 120 });

    const short = api(103);
    const topped = await loadLatestPayments(short.load, 103);
    expect(short.requested).toEqual([3, 2]);
    expect(topped.rows).toHaveLength(53);
    expect(topped.page).toBe(2);
  });

  it("corrects the page when the count changed", async () => {
    const { load, requested } = api(51);
    const history = await loadLatestPayments(load, 120);
    expect(requested).toEqual([3, 2, 1]);
    expect(history.rows).toHaveLength(51);
    expect(history.rows[0].id).toBe(51);
    expect(history.page).toBe(1);
  });

  it("loads older pages until the first", async () => {
    const { load } = api(160);
    let history = await loadLatestPayments(load, 160);
    expect(history.page).toBe(4);
    for (let step = 0; step < 3; step++) history = await loadOlderPayments(load, history);
    expect(history.page).toBe(1);
    expect(history.rows).toHaveLength(160);
    expect(history.rows.at(-1)?.id).toBe(1);
    expect(await loadOlderPayments(load, history)).toBe(history);
  });
});
