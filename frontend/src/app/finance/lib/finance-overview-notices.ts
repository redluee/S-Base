import type { FinanceActivity, FinanceDashboard, FinanceObservation, FinanceSnapshot } from "@backend/types/finance";

/** Most recent date with a known balance or an imported transaction, or null when there is none. */
export function latestDataDate(snapshot: FinanceSnapshot, activity?: FinanceActivity): string | null {
  const dates = [
    ...snapshot.accounts.map((account) => account.lastDate),
    ...(activity?.coverage ?? []).map((entry) => entry.lastDate),
  ].filter((date): date is string => !!date);
  return dates.length ? dates.reduce((latest, date) => (date > latest ? date : latest)) : null;
}

/** Names of the accounts without a known balance on the snapshot date; empty when the total is complete. */
export function missingBalanceAccounts(snapshot: FinanceSnapshot): string[] {
  if (snapshot.complete) return [];
  return snapshot.accounts.filter((account) => account.balanceCents === null).map((account) => account.name);
}

/** "none" without any known balance in the range, "insufficient" with fewer than two observed dates up to the end. */
export function historyNotice(
  hasBalances: boolean,
  observations: FinanceObservation[],
  accountIds: number[],
  end: string,
): "none" | "insufficient" | null {
  if (!hasBalances) return "none";
  const accounts = new Set(accountIds);
  const dates = new Set(
    observations
      .filter((observation) => accounts.has(observation.accountId) && observation.date <= end)
      .map((observation) => observation.date),
  );
  return dates.size < 2 ? "insufficient" : null;
}

/** Transactions behind the in/out figures, or null when the period has none (figures are unknown, not zero). */
export function activityScope(report: Pick<FinanceDashboard, "activity">): { count: number; excluded: number } | null {
  const activity = report.activity;
  if (!activity?.transactionCount) return null;
  return { count: activity.transactionCount, excluded: activity.excludedCount };
}
