import { describe, expect, it } from "bun:test";
import type { CashflowExpense } from "@/lib/api";
import {
  ALL_YEARS,
  byCategory,
  byMonth,
  defaultYear,
  EXPENSE_FILTERS,
  expenseDay,
  expenseLine,
  filterExpenses,
  NO_TRADE_NAME,
  totalLabel,
  WITH_RECEIPT,
  WITHOUT_RECEIPT,
  yearsOf,
} from "./expense-utils";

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

  it("filters on having a receipt or not", () => {
    const [first, ...rest] = list;
    const some = [{ ...first, receiptPdfPath: "/api/uploads/bon.pdf" }, ...rest];
    const has = (receipt: string) => ids(filterExpenses(some, { ...EXPENSE_FILTERS, receipt }, ALL_YEARS));
    expect(has(WITH_RECEIPT)).toEqual([1]);
    expect(has(WITHOUT_RECEIPT)).toEqual([2, 3, 4]);
  });
});

describe("totalLabel", () => {
  const label = (over: Partial<typeof EXPENSE_FILTERS>, year = "2026") => totalLabel({ ...EXPENSE_FILTERS, ...over }, year);

  it("calls a total a selection once something of the year is left out", () => {
    expect(label({ year: "2026", q: " " })).toBe("Uitgegeven in 2026");
    expect(label({}, ALL_YEARS)).toBe("Uitgegeven in alle jaren");
    for (const filter of [{ q: "trein" }, { category: "Reiskosten" }, { tradeNameId: NO_TRADE_NAME }, { receipt: WITH_RECEIPT }]) {
      expect(label(filter)).toBe("Selectie in 2026");
    }
    expect(label({ category: "Reiskosten" }, ALL_YEARS)).toBe("Selectie in alle jaren");
  });
});

describe("the date of an expense", () => {
  it("is the day in the Netherlands, or the day it was added when it has none", () => {
    expect(expenseDay({ date: Date.parse("2026-12-31T23:30:00Z"), createdAt: "2026-01-01 10:00:00" })).toBe("2027-01-01");
    expect(expenseDay({ date: null, createdAt: "2026-03-04 23:30:00" })).toBe("2026-03-05");
  });

  it("is in the row without the year", () => {
    expect(expenseLine(expense(1, "2026-12-20"))).toBe("20 dec · Reiskosten");
    expect(expenseLine(expense(1, "2026-12-20", { category: null }))).toBe("20 dec · Overig");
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
