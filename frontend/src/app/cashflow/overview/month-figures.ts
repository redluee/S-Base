import type { CashflowDashboardStats } from "@/lib/api";

export interface MonthFigures {
  /** "2026-03" */
  month: string;
  income: number;
  /** What still has to be paid, in the month on the invoice. */
  open: number;
  expenses: number;
}

export function monthFigures(year: number, stats: CashflowDashboardStats): MonthFigures[] {
  const income = new Map(stats.monthlyIncome.map((entry) => [entry.month, entry]));
  const expenses = new Map(stats.monthlyExpenses.map((entry) => [entry.month, entry.total]));
  return Array.from({ length: 12 }, (_, index) => {
    const month = `${year}-${String(index + 1).padStart(2, "0")}`;
    return {
      month,
      income: income.get(month)?.paid ?? 0,
      open: income.get(month)?.open ?? 0,
      expenses: expenses.get(month) ?? 0,
    };
  });
}

/** Round steps in whole euros for an axis that starts at zero and just covers the highest value. */
export function axisTicks(highest: number, steps = 4): number[] {
  if (highest <= 0) return [0];
  const rough = highest / steps;
  const magnitude = 10 ** Math.floor(Math.log10(rough));
  const step = [1, 2, 2.5, 5, 10].map((factor) => factor * magnitude).find((size) => size >= rough && Number.isInteger(size)) ?? 1;
  return Array.from({ length: Math.ceil(highest / step) + 1 }, (_, index) => index * step);
}

/** The month that is worth reading first: the current one, or else the last one with money in it. */
export function monthToShow(months: MonthFigures[], currentMonth: string): number {
  const current = months.findIndex((entry) => entry.month === currentMonth);
  if (current !== -1) return current;
  return Math.max(0, months.findLastIndex((entry) => entry.income + entry.open + entry.expenses > 0));
}
