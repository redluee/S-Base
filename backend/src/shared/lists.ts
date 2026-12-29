import { today } from "./dates";

export const LIST_KINDS = ["wishlist", "checklist", "collection"] as const;
export type ListKind = (typeof LIST_KINDS)[number];

export const COLLECTION_STYLES = ["plain", "quotes", "stages", "links"] as const;
export type CollectionStyle = (typeof COLLECTION_STYLES)[number];

export const ITEM_STATUSES = ["open", "busy", "done"] as const;
export type ItemStatus = (typeof ITEM_STATUSES)[number];

export const OPTION_VERDICTS = ["open", "chosen", "rejected"] as const;
export type OptionVerdict = (typeof OPTION_VERDICTS)[number];

export const GROUP_SCHEDULES = ["always", "daily", "mon", "tue", "wed", "thu", "fri", "sat", "sun"] as const;
export type GroupSchedule = (typeof GROUP_SCHEDULES)[number];

export const WEEKDAY_SCHEDULES = ["mon", "tue", "wed", "thu", "fri", "sat", "sun"] as const;
export type WeekdaySchedule = (typeof WEEKDAY_SCHEDULES)[number];

export const LIST_NAME_MAX = 60;
export const LIST_ITEM_TITLE_MAX = 2000;
export const LIST_AUTHOR_MAX = 120;
export const LIST_NOTE_MAX = 20_000;
export const LIST_URL_MAX = 4000;
export const LIST_PRICE_MAX_CENTS = 100_000_000;
export const LIST_PAGE_MAX = 99_999;
export const LIST_ID_PATTERN = "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$";

export function normalizeLine(value: string): string {
  return value.replace(/\s+/g, " ").trim();
}

export function normalizeUrl(value: string): string | null {
  const trimmed = value.trim();
  if (!trimmed || /\s/.test(trimmed) || trimmed.length > LIST_URL_MAX) return null;
  const candidate = /^[a-z][a-z0-9+.-]*:/i.test(trimmed) ? trimmed : `https://${trimmed}`;
  try {
    const url = new URL(candidate);
    const web = url.protocol === "http:" || url.protocol === "https:";
    return web && url.hostname.includes(".") ? url.href : null;
  } catch {
    return null;
  }
}

export interface PriceRange {
  min: number;
  max: number;
}

interface PricedOption {
  priceCents: number | null;
  verdict: OptionVerdict;
}

interface PricedWish {
  priceCents: number | null;
  priceMaxCents: number | null;
  options: PricedOption[];
}

export function wishPrice(wish: PricedWish): PriceRange | null {
  const chosen = wish.options.find((option) => option.verdict === "chosen" && option.priceCents !== null);
  if (chosen?.priceCents != null) return { min: chosen.priceCents, max: chosen.priceCents };
  if (wish.priceCents !== null) {
    return { min: wish.priceCents, max: Math.max(wish.priceCents, wish.priceMaxCents ?? wish.priceCents) };
  }
  const prices = wish.options.flatMap((o) => (o.verdict === "open" && o.priceCents !== null ? [o.priceCents] : []));
  return prices.length > 0 ? { min: Math.min(...prices), max: Math.max(...prices) } : null;
}

export interface WishTotal extends PriceRange {
  unpriced: number;
}

export function wishTotal(wishes: PricedWish[]): WishTotal {
  const total: WishTotal = { min: 0, max: 0, unpriced: 0 };
  for (const wish of wishes) {
    const price = wishPrice(wish);
    if (price) {
      total.min += price.min;
      total.max += price.max;
    } else {
      total.unpriced += 1;
    }
  }
  return total;
}

export function weekdayOf(day: string): WeekdaySchedule {
  const index = new Date(`${day}T12:00:00Z`).getUTCDay();
  return WEEKDAY_SCHEDULES[(index + 6) % 7];
}

export function isDueOn(schedule: GroupSchedule, day: string): boolean {
  return schedule === "always" || schedule === "daily" || schedule === weekdayOf(day);
}

export function checkDay(schedule: GroupSchedule, now: Date = new Date()): string {
  return schedule === "always" ? "" : today(now);
}

export interface Progress {
  done: number;
  total: number;
}

export function runProgress(
  items: { id: string; groupId: string | null }[],
  groups: { id: string; schedule: GroupSchedule }[],
  checks: { itemId: string; day: string }[],
  now: Date = new Date(),
): Progress {
  const day = today(now);
  const schedules = new Map(groups.map((group) => [group.id, group.schedule]));
  const checked = new Set(checks.map((check) => `${check.itemId}|${check.day}`));
  const due = items.flatMap((item) => {
    const schedule = (item.groupId && schedules.get(item.groupId)) || "always";
    return isDueOn(schedule, day) ? [`${item.id}|${checkDay(schedule, now)}`] : [];
  });
  return { done: due.filter((key) => checked.has(key)).length, total: due.length };
}

export interface RunSnapshotGroup {
  name: string | null;
  items: { title: string; checked: boolean }[];
}

interface SnapshotGroupSource {
  id: string;
  name: string;
  schedule: GroupSchedule;
  position: number;
}

interface SnapshotItemSource {
  id: string;
  groupId: string | null;
  title: string;
  position: number;
}

interface Positioned {
  id: string;
  position: number;
}

export const byPosition = (a: Positioned, b: Positioned): number => a.position - b.position || a.id.localeCompare(b.id);

export function buildRunSnapshot(
  groups: SnapshotGroupSource[],
  items: SnapshotItemSource[],
  checks: { itemId: string }[],
  now: Date = new Date(),
): RunSnapshotGroup[] {
  const day = today(now);
  const checked = new Set(checks.map((check) => check.itemId));
  const known = new Set(groups.map((group) => group.id));
  const section = (name: string | null, rows: SnapshotItemSource[], due: boolean): RunSnapshotGroup => ({
    name,
    items: rows
      .filter((item) => due || checked.has(item.id))
      .sort(byPosition)
      .map((item) => ({ title: item.title, checked: checked.has(item.id) })),
  });
  return [
    section(
      null,
      items.filter((item) => !item.groupId || !known.has(item.groupId)),
      true,
    ),
    ...[...groups].sort(byPosition).map((group) =>
      section(
        group.name,
        items.filter((item) => item.groupId === group.id),
        isDueOn(group.schedule, day),
      ),
    ),
  ].filter((entry) => entry.items.length > 0);
}
