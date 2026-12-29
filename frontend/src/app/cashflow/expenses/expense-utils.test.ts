import { describe, expect, it } from "bun:test";
import type { CashflowExpense } from "@/lib/api";
import { ALL_YEARS, byCategory, byMonth, defaultYear, EXPENSE_FILTERS, filterExpenses, NO_TRADE_NAME, yearsOf } from "./expense-utils";

function expense(id: number, date: string, over: Partial<CashflowExpense> = {}): CashflowExpense {
  return {
    id,
    userId: 1,
    description: `Uitgave ${id}`,
    category: "Reiskosten",
    amount: id * 10,
    date: Date.parse(date),
    tradeNameId: null,
    tradeNameDisplay: null,
    receiptPdfPath: null,
    receiptPdfName: null,
    notes: null,
    createdAt: "2026-01-01 10:00:00",
    ...over,
  };
}
const ids = (list: CashflowExpense[]) => list.map((item) => item.id);

const list = [
  expense(1, "2026-03-31"),
  expense(2, "2026-04-01", { category: null, description: "Café-abonnement", tradeNameId: 4, tradeNameDisplay: "Studio" }),
  expense(3, "2025-12-31", { category: "Software & Abonnementen", amount: 24.2 }),
  expense(4, "2026-04-20"),
];

describe("filterExpenses", () => {
  const find = (over: Partial<typeof EXPENSE_FILTERS>, year = ALL_YEARS) =>
    ids(filterExpenses(list, { ...EXPENSE_FILTERS, ...over }, year));

  it("keeps an expense in the calendar year of its date", () => {
    expect(find({}, "2026")).toEqual([1, 2, 4]);
    expect(find({}, "2025")).toEqual([3]);
  });

  it("searches text, category and amount without accents", () => {
    expect(find({ q: "cafe" })).toEqual([2]);
    expect(find({ q: "software" })).toEqual([3]);
    expect(find({ q: "24,20" })).toEqual([3]);
  });

  it("filters on a trade name or on having none", () => {
    expect(find({ tradeNameId: "4" })).toEqual([2]);
    expect(find({ tradeNameId: NO_TRADE_NAME })).toEqual([1, 3, 4]);
  });
});

describe("years", () => {
  it("shows the last year with expenses while the current one is empty", () => {
    expect(yearsOf(list)).toEqual(["2026", "2025"]);
    expect(defaultYear(list, "2026")).toBe("2026");
    expect(defaultYear(list, "2027")).toBe("2026");
    expect(defaultYear([], "2027")).toBe("2027");
  });
});

describe("groups", () => {
  it("groups per month, newest first, with a subtotal", () => {
    const months = byMonth(list);
    expect(months.map(({ key, total }) => [key, total])).toEqual([["2026-04", 60], ["2026-03", 10], ["2025-12", 24.2]]);
    expect(ids(months[0].expenses)).toEqual([4, 2]);
  });

  it("puts the largest category first and collects what has none", () => {
    expect(byCategory(list).map(({ key, total }) => [key, total])).toEqual([
      ["Reiskosten", 50],
      ["Software & Abonnementen", 24.2],
      ["Overig", 20],
    ]);
  });
});
