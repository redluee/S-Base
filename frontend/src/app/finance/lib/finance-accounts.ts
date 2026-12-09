import type { FinanceBalanceAccount, FinanceDashboard, FinanceData, FinanceSnapshot } from "@backend/types/finance";

export interface FinanceAccountCard {
  account: FinanceBalanceAccount;
  /** A stored account (editable). False for accounts the backend infers from transfers. */
  tracked: boolean;
  balanceCents: number | null;
  /** Date of the last known balance. */
  lastDate: string | null;
  incomeCents: number | null;
  spendingCents: number | null;
}

export interface FinanceAccountPoint {
  date: string;
  value: number;
}

/** The dashboard report covers the current month up to today. */
export function isCurrentMonthReport(report: FinanceDashboard | null, today: string): boolean {
  return !!report && report.startDate === `${today.slice(0, 7)}-01` && report.endDate === today;
}

/**
 * Account cards for the Accounts screen: open stored accounts, then inferred/untracked accounts from the
 * report, then archived accounts (still shown).
 */
export function financeAccountCards(data: FinanceData, month: FinanceDashboard | null): FinanceAccountCard[] {
  const snapshot = new Map(month?.end.accounts.map((entry) => [entry.id, entry]) ?? []);
  const activity = month?.activity ? new Map(month.activity.accounts.map((entry) => [entry.accountId, entry])) : null;
  const flow = (id: number) => ({
    incomeCents: activity ? (activity.get(id)?.incomeCents ?? 0) : null,
    spendingCents: activity ? (activity.get(id)?.spendingCents ?? 0) : null,
  });
  const stored = new Set(data.accounts.map((account) => account.id));
  const tracked = data.accounts.map((account): FinanceAccountCard => {
    const observed = data.observations
      .filter((entry) => entry.accountId === account.id && entry.date <= data.today)
      .reduce<{ date: string; balanceCents: number } | null>(
        (last, entry) => (!last || entry.date >= last.date ? entry : last),
        null,
      );
    const reported = snapshot.get(account.id);
    const fromReport = reported !== undefined && reported.balanceCents !== null;
    return {
      account,
      tracked: true,
      balanceCents: fromReport ? reported.balanceCents : (observed?.balanceCents ?? null),
      lastDate: fromReport ? (reported.lastDate ?? observed?.date ?? null) : (observed?.date ?? null),
      ...flow(account.id),
    };
  });
  const inferred = (month?.end.accounts ?? [])
    .filter((entry) => !stored.has(entry.id))
    .map(
      ({ balanceCents, lastDate, ...account }): FinanceAccountCard => ({
        account,
        tracked: false,
        balanceCents,
        lastDate,
        ...flow(account.id),
      }),
    );
  return [
    ...tracked.filter((card) => !card.account.archived),
    ...inferred.filter((card) => !card.account.archived),
    ...tracked.filter((card) => card.account.archived),
    ...inferred.filter((card) => card.account.archived),
  ];
}

/** "Across all accounts": the report's total for today, else the sum of the known card balances. */
export function financeAccountsTotal(cards: FinanceAccountCard[], month: FinanceDashboard | null): number | null {
  if (month && month.end.totalCents !== null) return month.end.totalCents;
  const known = cards.filter((card) => card.balanceCents !== null);
  return known.length ? known.reduce((sum, card) => sum + (card.balanceCents ?? 0), 0) : null;
}

/**
 * Daily balance series of one account from the report history: starts at the first known day, unknown days
 * after that take the previous balance. Null when fewer than two days are known.
 */
export function financeAccountSeries(history: FinanceSnapshot[], accountId: number): FinanceAccountPoint[] | null {
  const points: FinanceAccountPoint[] = [];
  let last: number | null = null;
  for (const point of history) {
    const value = point.accounts.find((account) => account.id === accountId)?.balanceCents ?? null;
    if (value !== null) last = value;
    if (last === null) continue;
    points.push({ date: point.date, value: last });
  }
  return points.length >= 2 ? points : null;
}
