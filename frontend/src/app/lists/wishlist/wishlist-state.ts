import { wishTotal, type WishTotal } from "@backend/shared/lists";
import type { ListGroup, ListItem } from "@backend/types/lists";

export const FILTER_ALL = "all";
export const FILTER_NONE = "none";

export function effectiveFilter(filter: string, groups: Pick<ListGroup, "id">[]): string {
  if (filter === FILTER_ALL) return filter;
  if (filter === FILTER_NONE) return groups.length > 0 ? filter : FILTER_ALL;
  return groups.some((group) => group.id === filter) ? filter : FILTER_ALL;
}

export function matchesFilter(item: Pick<ListItem, "groupId">, filter: string): boolean {
  if (filter === FILTER_ALL) return true;
  if (filter === FILTER_NONE) return item.groupId === null;
  return item.groupId === filter;
}

export interface WishSplit {
  open: ListItem[];
  done: ListItem[];
}

export function splitWishes(items: ListItem[], filter: string): WishSplit {
  const open: ListItem[] = [];
  const done: ListItem[] = [];
  for (const item of items) {
    if (!matchesFilter(item, filter)) continue;
    (item.status === "done" ? done : open).push(item);
  }
  done.sort((a, b) => (b.doneAt ?? "").localeCompare(a.doneAt ?? ""));
  return { open, done };
}

export function openCount(items: ListItem[], filter: string): number {
  return items.filter((item) => item.status !== "done" && matchesFilter(item, filter)).length;
}

export function totalOf(open: ListItem[]): WishTotal {
  return wishTotal(open);
}

export function toEuros(cents: number): number {
  return Math.round(cents / 100);
}

export interface EuroDigit {
  key: number;
  digit: number;
  separator: boolean;
}

export function euroDigits(euros: number): EuroDigit[] {
  const text = String(Math.max(0, Math.trunc(euros)));
  return Array.from(text, (char, i) => {
    const place = text.length - 1 - i;
    return { key: place, digit: Number(char), separator: place > 0 && place % 3 === 0 };
  });
}
