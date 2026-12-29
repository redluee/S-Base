import type { FinanceTransactionMethod } from "@backend/shared/finance";
import type { FinanceTransaction } from "@backend/types/finance";
import { parseMoney } from "./finance";

export interface FinanceSearch {
  name: string;
  min: string;
  max: string;
  from: string;
  to: string;
  method: "" | "unknown" | FinanceTransactionMethod;
}

export const emptySearch: FinanceSearch = { name: "", min: "", max: "", from: "", to: "", method: "" };

export function isSearching(search: FinanceSearch): boolean {
  return Object.values(search).some((value) => value.trim() !== "");
}

function bound(input: string): number | null {
  if (!input.trim()) return null;
  try {
    return Math.abs(parseMoney(input));
  } catch {
    return Number.NaN;
  }
}

export function searchError(search: FinanceSearch): string | null {
  const min = bound(search.min);
  const max = bound(search.max);
  if (Number.isNaN(min) || Number.isNaN(max)) return "finance.invalidMoney";
  if (min !== null && max !== null && min > max) return "finance.search.amountOrder";
  if (search.from && search.to && search.from > search.to) return "finance.search.dateOrder";
  return null;
}

/** Amounts compare without sign (in/out is the type filter). `from` without `to` means that single day. */
export function searchTransactions(entries: FinanceTransaction[], search: FinanceSearch): FinanceTransaction[] {
  if (searchError(search)) return [];
  const words = search.name.toLowerCase().split(/\s+/).filter(Boolean);
  const min = bound(search.min);
  const max = bound(search.max);
  const end = search.to || search.from;
  return entries.filter((entry) => {
    const amount = Math.abs(entry.amountCents);
    const text = `${entry.name} ${entry.description}`.toLowerCase();
    return (
      words.every((word) => text.includes(word)) &&
      (min === null || amount >= min) &&
      (max === null || amount <= max) &&
      (!search.from || entry.date >= search.from) &&
      (!end || entry.date <= end) &&
      (!search.method || (entry.method ?? "unknown") === search.method)
    );
  });
}
