import { type ItemStatus, LIST_PAGE_MAX } from "@backend/shared/lists";

export type Tier = 0 | 1 | 2 | 3 | 4;

const NEXT: Record<ItemStatus, ItemStatus> = { open: "busy", busy: "done", done: "open" };

export function nextStage(status: ItemStatus): ItemStatus {
  return NEXT[status];
}

export function stageCounts(items: { status: ItemStatus }[]): Record<ItemStatus, number> {
  const counts: Record<ItemStatus, number> = { open: 0, busy: 0, done: 0 };
  for (const item of items) counts[item.status] += 1;
  return counts;
}

export function parsePage(text: string): number | null {
  const page = Number(text.replace(/\D/g, ""));
  return page >= 1 ? Math.min(page, LIST_PAGE_MAX) : null;
}

export function pageOf(item: { status: ItemStatus; page?: number | null }): number | null {
  return item.status === "busy" ? (item.page ?? null) : null;
}

export interface AuthorCount {
  key: string;
  name: string;
  count: number;
}

export function authorKey(author: string | null | undefined): string {
  return (author ?? "").trim().toLocaleLowerCase("nl");
}

export function authorsOf(items: { author: string | null }[]): AuthorCount[] {
  const found = new Map<string, AuthorCount>();
  for (const item of items) {
    const key = authorKey(item.author);
    if (!key) continue;
    const entry = found.get(key);
    if (entry) entry.count += 1;
    else found.set(key, { key, name: (item.author ?? "").trim(), count: 1 });
  }
  return [...found.values()].sort((a, b) => b.count - a.count || a.name.localeCompare(b.name, "nl"));
}

export function byAuthor<T extends { author: string | null }>(items: T[], key: string | null): T[] {
  return key === null ? items : items.filter((item) => authorKey(item.author) === key);
}

const TIER_LIMITS = [60, 140, 280, 520];

export function quoteTier(length: number): Tier {
  const index = TIER_LIMITS.findIndex((limit) => length <= limit);
  return (index === -1 ? 4 : index) as Tier;
}

export function shuffled<T>(values: T[], random: () => number = Math.random): T[] {
  const result = [...values];
  for (let i = result.length - 1; i > 0; i -= 1) {
    const j = Math.floor(random() * (i + 1));
    [result[i], result[j]] = [result[j], result[i]];
  }
  return result;
}

export function stepIndex(index: number, direction: 1 | -1, length: number): number {
  if (length <= 0) return 0;
  return (index + direction + length) % length;
}

export function quoteCopyText(quote: { title: string; author: string | null }): string {
  const author = quote.author?.trim();
  return author ? `\u201C${quote.title}\u201D \u2014 ${author}` : `\u201C${quote.title}\u201D`;
}

export function swipeDirection(dx: number, dy: number, threshold = 48): 1 | -1 | null {
  if (Math.abs(dx) < threshold || Math.abs(dx) < Math.abs(dy) * 1.2) return null;
  return dx < 0 ? 1 : -1;
}

export function openExternal(url: string): void {
  window.open(url, "_blank", "noopener,noreferrer");
}
