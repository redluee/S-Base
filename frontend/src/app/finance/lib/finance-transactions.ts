import type { FinanceTransaction, FinanceTransactionPage } from "@backend/types/finance";
import { FINANCE_TRANSACTION_PAGE_SIZE_MAX } from "@backend/shared/finance";

export type FinanceTransactionPageLoader = (
  start: string,
  end: string,
  page: number,
  pageSize: number,
) => Promise<FinanceTransactionPage>;

/**
 * Loads every transaction in the inclusive range, the largest page size at a time.
 * Returns null when `cancelled()` turns true while loading (the caller drops the result).
 */
export async function loadFinanceTransactions(
  start: string,
  end: string,
  loadPage: FinanceTransactionPageLoader,
  cancelled: () => boolean = () => false,
): Promise<FinanceTransaction[] | null> {
  const entries: FinanceTransaction[] = [];
  for (let page = 1; ; page++) {
    if (cancelled()) return null;
    const result = await loadPage(start, end, page, FINANCE_TRANSACTION_PAGE_SIZE_MAX);
    if (cancelled()) return null;
    entries.push(...result.entries);
    if (page * result.pageSize >= result.total || result.entries.length === 0) return entries;
  }
}

export function transactionRangeKey(start: string, end: string): string {
  return `${start}|${end}`;
}
