import type { FinanceBreakdownGroup } from "@backend/types/finance";

/** IBAN in groups of four ("NL91 ABNA 0417 1643 00"); other identifiers are only compacted. */
export function formatIban(iban: string | null): string {
  if (!iban) return "";
  const compact = iban.replace(/\s/g, "").toUpperCase();
  return /^[A-Z]{2}\d{2}[A-Z0-9]+$/.test(compact) ? compact.replace(/(.{4})(?=.)/g, "$1 ") : compact;
}

/** Search is offered once there are more groups than this. */
export const BREAKDOWN_SEARCH_MIN = 6;

export function sharePercent(part: number, total: number): string {
  if (total <= 0) return "0%";
  const ratio = (part / total) * 100;
  if (ratio > 0 && ratio < 1) return "<1%";
  return `${Math.round(ratio)}%`;
}

export interface BreakdownItem {
  key: string;
  rank: string;
  name: string;
  /** Formatted IBAN, "" when unknown. */
  iban: string;
  /** Number of payments. */
  count: number;
  totalCents: number;
  share: string;
  /** Bar width in percent, relative to the largest item (at least 2). */
  width: number;
}

/** Ranks groups from largest to smallest, as in the design's breakdown sheet. */
export function breakdownItems(groups: FinanceBreakdownGroup[], totalCents: number): BreakdownItem[] {
  const ranked = groups.filter((group) => group.totalCents > 0).sort((a, b) => b.totalCents - a.totalCents);
  const max = ranked[0]?.totalCents ?? 1;
  return ranked.map((group, index) => ({
    key: group.key,
    rank: String(index + 1).padStart(2, "0"),
    name: group.name,
    iban: formatIban(group.iban),
    count: group.count,
    totalCents: group.totalCents,
    share: sharePercent(group.totalCents, totalCents),
    width: Math.max(2, (group.totalCents / max) * 100),
  }));
}

/** Items whose name or IBAN contains every search term (IBAN with or without spaces). */
export function filterBreakdownItems<T extends { name: string; iban: string }>(items: T[], query: string): T[] {
  const terms = query.trim().toLowerCase().split(/\s+/).filter(Boolean);
  if (!terms.length) return items;
  return items.filter((item) => {
    const haystack = `${item.name} ${item.iban}`.toLowerCase();
    const compact = haystack.replace(/\s/g, "");
    return terms.every((term) => haystack.includes(term) || compact.includes(term));
  });
}
