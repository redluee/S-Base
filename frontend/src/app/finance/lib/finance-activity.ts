import { financeCounterpartyName } from "@backend/shared/finance";
import type { FinanceActivity, FinanceTransaction } from "@backend/types/finance";
import { formatAbsMoney, formatSignedMoney } from "./finance-format";

export type ActivityKind = "in" | "out" | "transfer";
export type ActivityType = "all" | ActivityKind;
export type ActivitySort = "newest" | "oldest" | "largest" | "smallest";
export type ActivityGrouping = "day" | "source" | "account" | "type" | "none";

export const activityTypes: ActivityType[] = ["all", "in", "out", "transfer"];
export const activitySorts: ActivitySort[] = ["newest", "oldest", "largest", "smallest"];
export const activityGroupings: ActivityGrouping[] = ["day", "source", "account", "type", "none"];
export const ACTIVITY_PAGE = 30;

export interface ActivityOptions {
  type: ActivityType;
  sort: ActivitySort;
  group: ActivityGrouping;
}

export interface ActivityGroup {
  key: string;
  first: FinanceTransaction;
  rows: FinanceTransaction[];
  netCents: number;
  movedCents: number;
  absCents: number;
}

export interface ActivityResult {
  list: FinanceTransaction[];
  groups: ActivityGroup[];
  inCents: number;
  outCents: number;
}

/** Internal transfers follow the import's transfer detection (and manual overrides); they never count as in or out. */
export function activityKind(entry: FinanceTransaction): ActivityKind {
  if (entry.internalTransfer) return "transfer";
  return entry.amountCents > 0 ? "in" : "out";
}

const newest = (a: FinanceTransaction, b: FinanceTransaction) =>
  b.date.localeCompare(a.date) || b.id - a.id;

const comparators: Record<ActivitySort, (a: FinanceTransaction, b: FinanceTransaction) => number> = {
  newest,
  oldest: (a, b) => -newest(a, b),
  largest: (a, b) => Math.abs(b.amountCents) - Math.abs(a.amountCents) || newest(a, b),
  smallest: (a, b) => Math.abs(a.amountCents) - Math.abs(b.amountCents) || newest(a, b),
};

function groupKey(entry: FinanceTransaction, group: ActivityGrouping): string {
  if (group === "day") return entry.date;
  if (group === "source") return financeCounterpartyName(entry.name);
  if (group === "account") return String(entry.accountId);
  if (group === "type") return activityKind(entry);
  return "all";
}

export function buildActivity(entries: FinanceTransaction[], options: ActivityOptions): ActivityResult {
  const list = entries
    .filter((entry) => options.type === "all" || activityKind(entry) === options.type)
    .sort(comparators[options.sort]);
  let inCents = 0,
    outCents = 0;
  const groups: ActivityGroup[] = [];
  const byKey = new Map<string, ActivityGroup>();
  for (const entry of list) {
    const kind = activityKind(entry);
    if (kind === "in") inCents += entry.amountCents;
    else if (kind === "out") outCents -= entry.amountCents;
    const key = groupKey(entry, options.group);
    let group = byKey.get(key);
    if (!group) {
      group = { key, first: entry, rows: [], netCents: 0, movedCents: 0, absCents: 0 };
      byKey.set(key, group);
      groups.push(group);
    }
    group.rows.push(entry);
    if (kind === "transfer") group.movedCents += Math.abs(entry.amountCents);
    else group.netCents += entry.amountCents;
    group.absCents += Math.abs(entry.amountCents);
  }
  if (options.group === "day")
    groups.sort((a, b) => (options.sort === "oldest" ? a.key.localeCompare(b.key) : b.key.localeCompare(a.key)));
  else if (options.group !== "none") groups.sort((a, b) => b.absCents - a.absCents || a.key.localeCompare(b.key));
  return { list, groups, inCents, outCents };
}

/** Cuts the grouped list to the first `limit` rows; groups past the limit are dropped. */
export function visibleActivity(groups: ActivityGroup[], limit: number) {
  const visible: { group: ActivityGroup; rows: FinanceTransaction[]; offset: number }[] = [];
  let shown = 0;
  for (const group of groups) {
    if (shown >= limit) break;
    const rows = group.rows.slice(0, limit - shown);
    visible.push({ group, rows, offset: shown });
    shown += rows.length;
  }
  return { visible, shown };
}

/** Row amount: transfers unsigned (they move money, not gain or lose it), the rest signed, exact cents. */
export function activityAmount(entry: FinanceTransaction): string {
  return activityKind(entry) === "transfer" ? formatAbsMoney(entry.amountCents) : formatSignedMoney(entry.amountCents);
}

export interface ActivityTotals {
  count: number;
  inCents: number;
  outCents: number;
}

/**
 * Stat tile figures. Unfiltered, the backend's period activity (`report.activity`) is the source of truth: it applies
 * the same transfer exclusion, matches Overview, and is available before the transactions arrive. A type filter has
 * no backend equivalent, so filtered totals come from the loaded list. Null while neither is available.
 */
export function activityTotals(
  type: ActivityType,
  backend: FinanceActivity | undefined,
  result: ActivityResult | null,
): ActivityTotals | null {
  if (type === "all" && backend)
    return { count: backend.transactionCount, inCents: backend.incomeCents, outCents: backend.spendingCents };
  if (!result) return null;
  return { count: result.list.length, inCents: result.inCents, outCents: result.outCents };
}

