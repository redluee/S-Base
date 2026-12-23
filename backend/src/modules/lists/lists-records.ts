import { and, eq, isNull, max } from "drizzle-orm";
import db from "../../db/client";
import { listGroups, listItems, listOptions, listRuns, lists } from "../../db/schema";
import type { ListGroup, ListOption, SList } from "../../types/lists";
import { NotFoundError, orNotFound } from "../../utils/errors";
import { UPLOAD_URL_PREFIX } from "../../utils/uploads";

export type ListRow = typeof lists.$inferSelect;
export type GroupRow = typeof listGroups.$inferSelect;
export type ItemRow = typeof listItems.$inferSelect;
export type OptionRow = typeof listOptions.$inferSelect;
export type RunRow = typeof listRuns.$inferSelect;

export const imageUrlOf = (file: string | null): string | null => (file ? `${UPLOAD_URL_PREFIX}${file}` : null);

export function toList(row: ListRow): SList {
  return {
    id: row.id,
    kind: row.kind,
    style: row.style,
    name: row.name,
    color: row.color,
    icon: row.icon,
    position: row.position,
  };
}

export function toGroup(row: GroupRow): ListGroup {
  return { id: row.id, listId: row.listId, name: row.name, schedule: row.schedule, position: row.position };
}

export function toOption(row: OptionRow): ListOption {
  return {
    id: row.id,
    itemId: row.itemId,
    title: row.title,
    note: row.note,
    url: row.url,
    priceCents: row.priceCents,
    verdict: row.verdict,
    position: row.position,
    imageUrl: imageUrlOf(row.imageFile),
  };
}

export function findList(userId: number, id: string): ListRow | undefined {
  const row = db
    .select()
    .from(lists)
    .where(and(eq(lists.id, id), eq(lists.userId, userId)))
    .get();
  return row;
}

export function ownedList(userId: number, id: string): ListRow {
  return orNotFound(findList(userId, id), "lists.listNotFound");
}

export function activeList(userId: number, id: string): ListRow {
  const row = ownedList(userId, id);
  if (row.deletedAt) throw new NotFoundError("lists.listNotFound");
  return row;
}

export function findGroup(userId: number, id: string): GroupRow | undefined {
  const row = db
    .select({ row: listGroups })
    .from(listGroups)
    .innerJoin(lists, eq(lists.id, listGroups.listId))
    .where(and(eq(listGroups.id, id), eq(lists.userId, userId)))
    .get()?.row;
  return row;
}

export function ownedGroup(userId: number, id: string): GroupRow {
  return orNotFound(findGroup(userId, id), "lists.groupNotFound");
}

export function findItem(userId: number, id: string): ItemRow | undefined {
  const row = db
    .select({ row: listItems })
    .from(listItems)
    .innerJoin(lists, eq(lists.id, listItems.listId))
    .where(and(eq(listItems.id, id), eq(lists.userId, userId)))
    .get()?.row;
  return row;
}

export function ownedItem(userId: number, id: string): ItemRow {
  return orNotFound(findItem(userId, id), "lists.itemNotFound");
}

export function activeItem(userId: number, id: string): ItemRow {
  const row = ownedItem(userId, id);
  if (row.deletedAt) throw new NotFoundError("lists.itemNotFound");
  return row;
}

export function findOption(userId: number, id: string): OptionRow | undefined {
  const row = db
    .select({ row: listOptions })
    .from(listOptions)
    .innerJoin(listItems, eq(listItems.id, listOptions.itemId))
    .innerJoin(lists, eq(lists.id, listItems.listId))
    .where(and(eq(listOptions.id, id), eq(lists.userId, userId)))
    .get()?.row;
  return row;
}

export function ownedOption(userId: number, id: string): OptionRow {
  return orNotFound(findOption(userId, id), "lists.optionNotFound");
}

export function findRun(userId: number, id: string): RunRow | undefined {
  const row = db
    .select({ row: listRuns })
    .from(listRuns)
    .innerJoin(lists, eq(lists.id, listRuns.listId))
    .where(and(eq(listRuns.id, id), eq(lists.userId, userId)))
    .get()?.row;
  return row;
}

export function ownedRun(userId: number, id: string): RunRow {
  return orNotFound(findRun(userId, id), "lists.runNotFound");
}

export function exists(
  table: typeof lists | typeof listGroups | typeof listItems | typeof listOptions | typeof listRuns,
  id: string,
) {
  return db.select({ id: table.id }).from(table).where(eq(table.id, id)).get() !== undefined;
}

export function nextListPosition(userId: number): number {
  const row = db
    .select({ top: max(lists.position) })
    .from(lists)
    .where(and(eq(lists.userId, userId), isNull(lists.deletedAt)))
    .get();
  return (row?.top ?? 0) + 1;
}

export function nextGroupPosition(listId: string): number {
  const row = db
    .select({ top: max(listGroups.position) })
    .from(listGroups)
    .where(and(eq(listGroups.listId, listId), isNull(listGroups.deletedAt)))
    .get();
  return (row?.top ?? 0) + 1;
}

export function nextItemPosition(listId: string): number {
  const row = db
    .select({ top: max(listItems.position) })
    .from(listItems)
    .where(and(eq(listItems.listId, listId), isNull(listItems.deletedAt)))
    .get();
  return (row?.top ?? 0) + 1;
}

export function nextOptionPosition(itemId: string): number {
  const row = db
    .select({ top: max(listOptions.position) })
    .from(listOptions)
    .where(and(eq(listOptions.itemId, itemId), isNull(listOptions.deletedAt)))
    .get();
  return (row?.top ?? 0) + 1;
}
