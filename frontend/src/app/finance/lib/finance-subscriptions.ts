import type {
  FinanceSubscription,
  FinanceSubscriptionCadence,
  FinanceTransaction,
  FinanceTransactionPage,
} from "@backend/types/finance";

/** Cadence options in the add sheet, most frequent first. */
export const subscriptionCadences: FinanceSubscriptionCadence[] = [
  "weekly",
  "fortnightly",
  "fourWeekly",
  "monthly",
  "quarterly",
  "yearly",
  "irregular",
];

type Step = { days: number } | { months: number };

const cadenceSteps: Record<Exclude<FinanceSubscriptionCadence, "irregular">, Step> = {
  weekly: { days: 7 },
  fortnightly: { days: 14 },
  fourWeekly: { days: 28 },
  monthly: { months: 1 },
  quarterly: { months: 3 },
  yearly: { months: 12 },
};

const dayMs = 86_400_000;

function utc(date: string): number {
  return Date.UTC(Number(date.slice(0, 4)), Number(date.slice(5, 7)) - 1, Number(date.slice(8, 10)));
}

function iso(time: number): string {
  return new Date(time).toISOString().slice(0, 10);
}

function plusMonths(date: string, months: number): string {
  const index = Number(date.slice(0, 4)) * 12 + Number(date.slice(5, 7)) - 1 + months;
  const year = Math.floor(index / 12);
  const month = index % 12;
  const last = new Date(Date.UTC(year, month + 1, 0)).getUTCDate();
  return iso(Date.UTC(year, month, Math.min(Number(date.slice(8, 10)), last)));
}

/** The `n`th payment date after `lastDate` for a fixed cadence (months keep the original day, clamped to month end). */
export function paymentDateAfter(lastDate: string, cadence: Exclude<FinanceSubscriptionCadence, "irregular">, n: number): string {
  const step = cadenceSteps[cadence];
  return "months" in step ? plusMonths(lastDate, step.months * n) : iso(utc(lastDate) + step.days * n * dayMs);
}

/**
 * Expected next payment dates strictly after `today`, projected from the last payment.
 * Irregular subscriptions have no schedule and return an empty list.
 */
export function upcomingPayments(
  entry: Pick<FinanceSubscription, "cadence" | "lastDate">,
  today: string,
  count = 3,
): string[] {
  const { cadence } = entry;
  if (cadence === "irregular") return [];
  const out: string[] = [];
  for (let n = 1; out.length < count && n < 10_000; n++) {
    const date = paymentDateAfter(entry.lastDate, cadence, n);
    if (date > today) out.push(date);
  }
  return out;
}

/** Active subscriptions first, keeping the server order inside each group. */
export function orderSubscriptions<T extends Pick<FinanceSubscription, "active">>(entries: readonly T[]): T[] {
  return [...entries.filter((entry) => entry.active), ...entries.filter((entry) => !entry.active)];
}

export function subscriptionCounts(entries: readonly Pick<FinanceSubscription, "active">[]) {
  const active = entries.filter((entry) => entry.active).length;
  return { active, inactive: entries.length - active };
}

/** Page holding the most recent payments (the API pages oldest first, 50 per page). */
export function lastPaymentsPage(total: number, pageSize = 50): number {
  return Math.max(1, Math.ceil(total / pageSize));
}

/** Payments sorted newest first (date, then id), without duplicates. */
export function newestPaymentsFirst(...lists: readonly (readonly FinanceTransaction[])[]): FinanceTransaction[] {
  const byId = new Map<number, FinanceTransaction>();
  for (const list of lists) for (const payment of list) byId.set(payment.id, payment);
  return [...byId.values()].sort((a, b) => b.date.localeCompare(a.date) || b.id - a.id);
}

export type PaymentPageLoader = (page: number) => Promise<FinanceTransactionPage>;

/** Loaded payment history: rows newest first, `page` is the oldest API page loaded (older pages remain when > 1). */
export interface PaymentHistory {
  rows: FinanceTransaction[];
  page: number;
  total: number;
}

/**
 * Loads the newest payments. The API pages oldest first, so this starts at the last page (from the expected
 * count, corrected once when the count changed) and also takes the page before it when the last one is short.
 */
export async function loadLatestPayments(loadPage: PaymentPageLoader, expectedTotal: number, minRows = 10): Promise<PaymentHistory> {
  let result = await loadPage(lastPaymentsPage(expectedTotal));
  const last = lastPaymentsPage(result.total, result.pageSize);
  if (result.page !== last) result = await loadPage(last);
  let rows = newestPaymentsFirst(result.entries);
  let page = result.page;
  if (rows.length < minRows && page > 1) {
    const previous = await loadPage(page - 1);
    rows = newestPaymentsFirst(rows, previous.entries);
    page = previous.page;
  }
  return { rows, page, total: result.total };
}

/** Loads the next older page and appends it to the history. */
export async function loadOlderPayments(loadPage: PaymentPageLoader, history: PaymentHistory): Promise<PaymentHistory> {
  if (history.page <= 1) return history;
  const result = await loadPage(history.page - 1);
  return { rows: newestPaymentsFirst(history.rows, result.entries), page: result.page, total: result.total };
}
