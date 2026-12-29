import { DEFAULT_EXPENSE_CATEGORY, sumAmounts } from "@backend/shared/cashflow";
import { parseDateString, today } from "@backend/shared/dates";
import type { CashflowExpense } from "@/lib/api";
import { amountTexts, matchesSearch } from "../search";

export const DEFAULT_CATEGORIES = [
  "Software & Abonnementen",
  "Hardware & Apparatuur",
  "Kantoor & Werkplek",
  "Reiskosten",
  "Marketing & Verkoop",
  "Administratie & Verzekeringen",
  DEFAULT_EXPENSE_CATEGORY,
];

/** `year` is empty until one is chosen; the page then shows `defaultYear`. */
export const EXPENSE_FILTERS = { q: "", year: "", category: "", tradeNameId: "" };
export type ExpenseFilters = typeof EXPENSE_FILTERS;
export const ALL_YEARS = "all";
export const NO_TRADE_NAME = "none";

type Dated = Pick<CashflowExpense, "date" | "createdAt">;

export function expenseMoment(expense: Dated): number {
  return expense.date ?? parseDateString(expense.createdAt).getTime();
}

/** "2026-03" */
export const expenseMonth = (expense: Dated) => today(new Date(expenseMoment(expense))).slice(0, 7);

export const categoryOf = (expense: Pick<CashflowExpense, "category">) => expense.category || DEFAULT_EXPENSE_CATEGORY;

export function yearsOf(expenses: Dated[]): string[] {
  return [...new Set(expenses.map((expense) => expenseMonth(expense).slice(0, 4)))].sort().reverse();
}

/** This year, or while that is still empty the last year with expenses. */
export function defaultYear(expenses: Dated[], currentYear: string): string {
  const years = yearsOf(expenses);
  return years.includes(currentYear) ? currentYear : (years[0] ?? currentYear);
}

/** Everything but the category, so the breakdown per category can show what else there is. */
export function filterExpenses(expenses: CashflowExpense[], filters: ExpenseFilters, year: string): CashflowExpense[] {
  return expenses.filter((expense) => {
    if (year !== ALL_YEARS && !expenseMonth(expense).startsWith(`${year}-`)) return false;
    if (filters.tradeNameId === NO_TRADE_NAME && expense.tradeNameId !== null) return false;
    if (filters.tradeNameId && filters.tradeNameId !== NO_TRADE_NAME && String(expense.tradeNameId) !== filters.tradeNameId) {
      return false;
    }
    return matchesSearch(filters.q, [
      expense.description,
      expense.notes,
      categoryOf(expense),
      expense.tradeNameDisplay,
      ...amountTexts(expense.amount),
    ]);
  });
}

export const totalOf = (expenses: Pick<CashflowExpense, "amount">[]) => sumAmounts(expenses.map(({ amount }) => amount));

export interface ExpenseGroup {
  key: string;
  total: number;
  expenses: CashflowExpense[];
}

function groupBy(expenses: CashflowExpense[], keyOf: (expense: CashflowExpense) => string): ExpenseGroup[] {
  const groups = new Map<string, CashflowExpense[]>();
  for (const expense of expenses) {
    const key = keyOf(expense);
    groups.set(key, [...(groups.get(key) ?? []), expense]);
  }
  return [...groups].map(([key, list]) => ({ key, total: totalOf(list), expenses: list }));
}

/** Newest month first, and the newest expense first within it. */
export function byMonth(expenses: CashflowExpense[]): ExpenseGroup[] {
  const newestFirst = [...expenses].sort((a, b) => expenseMoment(b) - expenseMoment(a) || b.id - a.id);
  return groupBy(newestFirst, expenseMonth);
}

/** The category with the highest amount first. */
export function byCategory(expenses: CashflowExpense[]): ExpenseGroup[] {
  return groupBy(expenses, categoryOf).sort((a, b) => b.total - a.total || a.key.localeCompare(b.key, "nl"));
}
