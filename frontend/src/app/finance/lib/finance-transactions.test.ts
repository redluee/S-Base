import { describe, expect, it } from "bun:test";
import type { FinanceTransaction } from "@backend/types/finance";
import { FINANCE_TRANSACTION_PAGE_SIZE_MAX } from "@backend/shared/finance";
import { loadFinanceTransactions, transactionRangeKey } from "./finance-transactions";

const entry = (id: number): FinanceTransaction => ({
  id, accountId: 1, date: "2025-01-01", amountCents: -100, name: "Sample transaction", description: "", internalTransfer: false, automaticTransfer: false,
});

describe("Shared transaction loader", () => {
  it("loads every page of the range at the largest page size", async () => {
    const calls: [string, string, number, number][] = [];
    const entries = await loadFinanceTransactions("2025-01-01", "2025-01-31", async (start, end, page, pageSize) => {
      calls.push([start, end, page, pageSize]);
      return { entries: [entry(page)], page, pageSize: 1, total: 3 };
    });
    expect(calls).toEqual([1, 2, 3].map((page) => ["2025-01-01", "2025-01-31", page, FINANCE_TRANSACTION_PAGE_SIZE_MAX]));
    expect(entries?.map((value) => value.id)).toEqual([1, 2, 3]);
  });
  it("stops on an empty page", async () => {
    let calls = 0;
    const entries = await loadFinanceTransactions("2025-01-01", "2025-01-31", async (_start, _end, page) => {
      calls++;
      return { entries: [], page, pageSize: 10, total: 50 };
    });
    expect(entries).toEqual([]);
    expect(calls).toBe(1);
  });
  it("drops a stale response before requesting further pages", async () => {
    let cancelled = false;
    let calls = 0;
    const entries = await loadFinanceTransactions("2025-01-01", "2025-01-31", async (_start, _end, page) => {
      calls++;
      cancelled = true;
      return { entries: [entry(1)], page, pageSize: 1, total: 2 };
    }, () => cancelled);
    expect(entries).toBeNull();
    expect(calls).toBe(1);
  });
  it("keys ranges by start and end", () => {
    expect(transactionRangeKey("2025-01-01", "2025-01-31")).toBe("2025-01-01|2025-01-31");
  });
});
