import { describe, expect, it } from "bun:test";
import type { FinanceTransaction } from "@backend/types/finance";
import { emptySearch, isSearching, searchError, searchTransactions, type FinanceSearch } from "./finance-search";

const entry = (id: number, extra: Partial<FinanceTransaction>): FinanceTransaction => ({
  id,
  accountId: 1,
  date: "2025-03-01",
  amountCents: -1000,
  name: "Sample shop",
  description: "",
  internalTransfer: false,
  automaticTransfer: false,
  ...extra,
});

const entries = [
  entry(1, { method: "ideal" }),
  entry(2, { date: "2025-03-05", amountCents: 2500, name: "Sample employer", method: "transfer" }),
  entry(3, { date: "2025-04-01", amountCents: -5000, description: "Order 42" }),
];
const ids = (search: Partial<FinanceSearch>) =>
  searchTransactions(entries, { ...emptySearch, ...search }).map((item) => item.id);

describe("finance search", () => {
  it("matches every word in the name or description", () => {
    expect(ids({ name: "SHOP 42" })).toEqual([3]);
  });

  it("filters an amount range without the sign", () => {
    expect(ids({ min: "10", max: "25,00" })).toEqual([1, 2]);
  });

  it("filters a single day and a range", () => {
    expect(ids({ from: "2025-03-05" })).toEqual([2]);
    expect(ids({ from: "2025-03-01", to: "2025-03-31" })).toEqual([1, 2]);
    expect(ids({ to: "2025-03-01" })).toEqual([1]);
  });

  it("filters the payment type, including unknown", () => {
    expect(ids({ method: "ideal" })).toEqual([1]);
    expect(ids({ method: "unknown" })).toEqual([3]);
  });

  it("reports invalid input and knows when it is active", () => {
    expect(searchError({ ...emptySearch, min: "abc" })).toBe("finance.invalidMoney");
    expect(searchError({ ...emptySearch, min: "20", max: "10" })).toBe("finance.search.amountOrder");
    expect(searchError({ ...emptySearch, from: "2025-03-02", to: "2025-03-01" })).toBe("finance.search.dateOrder");
    expect(isSearching(emptySearch)).toBe(false);
    expect(isSearching({ ...emptySearch, name: "a" })).toBe(true);
  });
});
