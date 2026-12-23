import { checkDay, isDueOn, runProgress, wishTotal, type Progress, type WishTotal } from "@backend/shared/lists";
import { today } from "@backend/shared/dates";
import type { ListItem, SList } from "@backend/types/lists";
import type { ListsIndex } from "./selectors";

export interface WishlistPreview {
  kind: "wishlist";
  total: WishTotal;
  open: number;
  images: string[];
}

export interface ChecklistPreview {
  kind: "checklist";
  progress: Progress;
  running: boolean;
  next: ListItem | null;
}

export interface CollectionPreview {
  kind: "collection";
  style: "plain" | "quotes" | "stages" | "links";
  count: number;
  quote: ListItem | null;
  first: ListItem[];
  busy: ListItem[];
}

export type TilePreview = WishlistPreview | ChecklistPreview | CollectionPreview;

export function dayNumber(now: Date): number {
  return Math.floor(Date.parse(`${today(now)}T00:00:00Z`) / 86_400_000);
}

export function quoteOfTheDay(items: ListItem[], now: Date = new Date()): ListItem | null {
  if (items.length === 0) return null;
  return items[dayNumber(now) % items.length];
}

function wishlistPreview(index: ListsIndex, list: SList): WishlistPreview {
  const open = index.itemsOf(list.id).filter((item) => item.status !== "done");
  const priced = open.map((item) => ({ ...item, options: index.optionsOf(item.id) }));
  const images = priced.flatMap((item) => {
    const chosen = item.options.find((option) => option.verdict === "chosen")?.imageUrl;
    const url = chosen ?? item.imageUrl ?? item.options.find((option) => option.imageUrl)?.imageUrl;
    return url ? [url] : [];
  });
  return { kind: "wishlist", total: wishTotal(priced), open: open.length, images: images.slice(0, 3) };
}

function checklistPreview(index: ListsIndex, list: SList, now: Date): ChecklistPreview {
  const items = index.itemsOf(list.id);
  const groups = index.groupsOf(list.id);
  const run = index.openRun(list.id);
  const checks = run?.checks ?? [];
  const day = today(now);
  const schedules = new Map(groups.map((group) => [group.id, group.schedule]));
  const checked = new Set(checks.map((check) => `${check.itemId}|${check.day}`));
  const order = new Map(groups.map((group, i) => [group.id, i]));
  const ranked = [...items].sort(
    (a, b) => (order.get(a.groupId ?? "") ?? -1) - (order.get(b.groupId ?? "") ?? -1) || a.position - b.position,
  );
  const next =
    ranked.find((item) => {
      const schedule = (item.groupId && schedules.get(item.groupId)) || "always";
      return isDueOn(schedule, day) && !checked.has(`${item.id}|${checkDay(schedule, now)}`);
    }) ?? null;
  return { kind: "checklist", progress: runProgress(items, groups, checks, now), running: run !== undefined, next };
}

function collectionPreview(index: ListsIndex, list: SList, now: Date): CollectionPreview {
  const style = list.style ?? "plain";
  const all = index.itemsOf(list.id);
  const open = all.filter((item) => item.status !== "done");
  return {
    kind: "collection",
    style,
    count: style === "quotes" ? all.length : open.length,
    quote: style === "quotes" ? quoteOfTheDay(all, now) : null,
    first: open.slice(0, 3),
    busy: all.filter((item) => item.status === "busy").slice(0, 3),
  };
}

export function tilePreview(index: ListsIndex, list: SList, now: Date = new Date()): TilePreview {
  if (list.kind === "wishlist") return wishlistPreview(index, list);
  if (list.kind === "checklist") return checklistPreview(index, list, now);
  return collectionPreview(index, list, now);
}
