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

/** Payments sorted newest first (date, then id), without duplicates. */
export function newestPaymentsFirst(...lists: readonly (readonly FinanceTransaction[])[]): FinanceTransaction[] {
  const byId = new Map<number, FinanceTransaction>();
  for (const list of lists) for (const payment of list) byId.set(payment.id, payment);
  return [...byId.values()].sort((a, b) => b.date.localeCompare(a.date) || b.id - a.id);
}

export type PaymentPageLoader = (page: number) => Promise<FinanceTransactionPage>;

/** Loaded payment history: rows newest first, `page` is the last API page loaded (the API pages newest first). */
export interface PaymentHistory {
  rows: FinanceTransaction[];
  page: number;
  hasOlder: boolean;
}

/** Loads the newest page of payments, or the next older page after `history`. */
export async function loadPayments(loadPage: PaymentPageLoader, history?: PaymentHistory): Promise<PaymentHistory> {
  const result = await loadPage((history?.page ?? 0) + 1);
  return {
    rows: newestPaymentsFirst(history?.rows ?? [], result.entries),
    page: result.page,
    hasOlder: result.page * result.pageSize < result.total,
  };
}
