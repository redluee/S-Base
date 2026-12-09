import type { FinanceSnapshot, FinanceTransaction } from "@backend/types/finance";

/** Transactions of the given accounts grouped per date (for the chart's scrub card). */
export function historyTransactionsByDate(entries: FinanceTransaction[], accountIds: number[]) {
  const accounts = new Set(accountIds);
  const dates = new Map<string, FinanceTransaction[]>();
  for (const entry of entries) {
    if (!accounts.has(entry.accountId)) continue;
    const group = dates.get(entry.date) ?? [];
    group.push(entry);
    dates.set(entry.date, group);
  }
  return dates;
}

export interface FinanceHistoryPoint {
  date: string;
  value: number | null;
  savingsValue: number | null;
  known: number;
  expected: number;
}

export function financeHistoryPoints(
  history: FinanceSnapshot[],
  series: string,
): FinanceHistoryPoint[] {
  return history.map((point) => {
    const savings = point.accounts.filter(
      (account) => account.type === "savings",
    );
    const savingsValue =
      savings.length &&
      savings.every((account) => account.balanceCents !== null)
        ? savings.reduce((sum, account) => sum + account.balanceCents!, 0)
        : null;
    if (series === "total")
      return {
        date: point.date,
        value: point.complete ? point.totalCents : null,
        savingsValue,
        known: point.known,
        expected: point.expected,
      };
    const accounts =
      series === "savings"
        ? savings
        : point.accounts.filter((account) => account.id === Number(series));
    const known = accounts.filter(
      (account) => account.balanceCents !== null,
    ).length;
    return {
      date: point.date,
      value:
        accounts.length && known === accounts.length
          ? accounts.reduce((sum, account) => sum + account.balanceCents!, 0)
          : null,
      savingsValue: null,
      known,
      expected: accounts.length,
    };
  });
}
