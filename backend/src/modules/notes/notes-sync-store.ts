import { and, asc, desc, eq, gt, inArray, lte, max } from "drizzle-orm";
import db from "../../db/client";
import { notesChanges, notesFiles, notesItems, notesVersions } from "../../db/schema/notes";
import type { NotesChange, NotesItem, NotesItemMeta } from "../../shared/notes";
import { NotFoundError } from "../../utils/errors";
import { mediaUrls } from "./notes-export-format";

export type NotesItemRow = typeof notesItems.$inferSelect;
type Tx = Parameters<Parameters<typeof db.transaction>[0]>[0];
export type NotesDb = typeof db | Tx;

function asItem(value: NotesItemMeta & { data: unknown }): NotesItem {
  return value as NotesItem;
}

export function rowToItem(row: NotesItemRow): NotesItem {
  return asItem({
    id: row.id,
    type: row.type,
    createdAt: row.createdAt,
    updatedAt: row.updatedAt,
    revision: row.revision,
    seq: row.seq,
    context: row.context,
    subcategory: row.subcategory,
    private: row.private,
    conflict: row.conflict,
    archivedAt: row.archivedAt,
    deletedAt: row.deletedAt,
    data: JSON.parse(row.data),
  });
}

export function changeToItem(
  change: NotesChange,
  meta: { revision: number; seq: number; updatedAt: number; conflict: boolean },
): NotesItem {
  return asItem({
    id: change.id,
    type: change.type,
    createdAt: change.createdAt,
    context: change.context,
    subcategory: change.subcategory,
    private: change.private,
    archivedAt: change.archivedAt,
    deletedAt: change.deletedAt,
    ...meta,
    data: change.data,
  });
}

export function itemColumns(item: NotesItem) {
  return {
    type: item.type,
    revision: item.revision,
    seq: item.seq,
    context: item.context,
    subcategory: item.subcategory,
    private: item.private,
    conflict: item.conflict,
    archivedAt: item.archivedAt,
    deletedAt: item.deletedAt,
    createdAt: item.createdAt,
    updatedAt: item.updatedAt,
    data: JSON.stringify(item.data),
  };
}

export function findRow(tx: NotesDb, id: string): NotesItemRow | undefined {
  return tx.select().from(notesItems).where(eq(notesItems.id, id)).get();
}

export function ownedRow(tx: NotesDb, userId: number, id: string): NotesItemRow {
  const row = findRow(tx, id);
  if (!row || row.userId !== userId) throw new NotFoundError("notes.itemNotFound");
  return row;
}

export function nextSeq(tx: NotesDb, userId: number, itemId: string, now: number): number {
  return tx.insert(notesChanges).values({ userId, itemId, createdAt: now }).returning().get().seq;
}

export function addVersion(
  tx: NotesDb,
  userId: number,
  item: NotesItem,
  baseRevision: number,
  deviceId: string,
  conflict: boolean,
): void {
  tx.insert(notesVersions)
    .values({
      itemId: item.id,
      userId,
      revision: item.revision,
      baseRevision,
      deviceId,
      conflict,
      snapshot: JSON.stringify(item),
      createdAt: item.updatedAt,
    })
    .run();
}

export function saveItem(tx: NotesDb, userId: number, item: NotesItem, exists: boolean): void {
  if (exists) {
    tx.update(notesItems).set(itemColumns(item)).where(eq(notesItems.id, item.id)).run();
  } else {
    tx.insert(notesItems)
      .values({ id: item.id, userId, ...itemColumns(item) })
      .run();
  }
}

export function itemsSince(userId: number, since: number, limit: number): NotesItemRow[] {
  return db
    .select()
    .from(notesItems)
    .where(and(eq(notesItems.userId, userId), gt(notesItems.seq, since)))
    .orderBy(asc(notesItems.seq))
    .limit(limit)
    .all();
}

export function latestSeq(userId: number): number {
  return (
    db
      .select({ seq: max(notesChanges.seq) })
      .from(notesChanges)
      .where(eq(notesChanges.userId, userId))
      .get()?.seq ?? 0
  );
}

export function changedIdsBetween(userId: number, since: number, upTo: number): string[] {
  const rows = db
    .selectDistinct({ itemId: notesChanges.itemId })
    .from(notesChanges)
    .where(and(eq(notesChanges.userId, userId), gt(notesChanges.seq, since), lte(notesChanges.seq, upTo)))
    .all();
  return rows.map((r) => r.itemId);
}

export function versionRows(itemId: string) {
  return db
    .select()
    .from(notesVersions)
    .where(eq(notesVersions.itemId, itemId))
    .orderBy(desc(notesVersions.revision))
    .all();
}

export function versionRow(tx: NotesDb, itemId: string, revision: number) {
  return tx
    .select()
    .from(notesVersions)
    .where(and(eq(notesVersions.itemId, itemId), eq(notesVersions.revision, revision)))
    .get();
}

export function deleteItem(tx: NotesDb, itemId: string): void {
  tx.delete(notesVersions).where(eq(notesVersions.itemId, itemId)).run();
  tx.delete(notesItems).where(eq(notesItems.id, itemId)).run();
}

function versionSnapshots(tx: NotesDb, where: ReturnType<typeof eq>): NotesItem[] {
  return tx
    .select({ snapshot: notesVersions.snapshot })
    .from(notesVersions)
    .where(where)
    .all()
    .map((row) => JSON.parse(row.snapshot));
}

export function itemMedia(tx: NotesDb, itemId: string): string[] {
  const rows = tx.select().from(notesItems).where(eq(notesItems.id, itemId)).all().map(rowToItem);
  return mediaUrls([...rows, ...versionSnapshots(tx, eq(notesVersions.itemId, itemId))]);
}

export function userMedia(tx: NotesDb, userId: number): Set<string> {
  const rows = tx.select().from(notesItems).where(eq(notesItems.userId, userId)).all().map(rowToItem);
  return new Set(mediaUrls([...rows, ...versionSnapshots(tx, eq(notesVersions.userId, userId))]));
}

export function deleteFileRows(tx: NotesDb, userId: number, urls: string[]): string[] {
  if (urls.length === 0) return [];
  return tx
    .delete(notesFiles)
    .where(and(eq(notesFiles.userId, userId), inArray(notesFiles.url, urls)))
    .returning({ url: notesFiles.url })
    .all()
    .map((row) => row.url);
}
