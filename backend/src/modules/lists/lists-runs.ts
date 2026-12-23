import { and, eq, inArray, isNull } from "drizzle-orm";
import db from "../../db/client";
import { listChecks, listGroups, listItems, listRuns } from "../../db/schema";
import { isCalendarDate } from "../../shared/dates";
import type { ListCheck, ListRun, RunPatch, RunSnapshotGroup } from "../../types/lists";
import { ConflictError, NotFoundError, ValidationError } from "../../utils/errors";
import { buildRunSnapshot } from "./lists-snapshots";
import { cleanNote, cleanTitle, nowIso } from "./lists-validation";
import { activeItem, activeList, exists, findRun, ownedRun, type RunRow } from "./lists-records";

export function parseSnapshot(raw: string | null): RunSnapshotGroup[] | null {
  if (!raw) return null;
  try {
    return JSON.parse(raw) as RunSnapshotGroup[];
  } catch {
    return null;
  }
}

export function hydrateRuns(rows: RunRow[]): ListRun[] {
  if (rows.length === 0) return [];
  const checks = db
    .select()
    .from(listChecks)
    .where(
      inArray(
        listChecks.runId,
        rows.map((row) => row.id),
      ),
    )
    .orderBy(listChecks.id)
    .all();
  const byRun = new Map<string, ListCheck[]>();
  for (const check of checks)
    byRun.set(check.runId, [...(byRun.get(check.runId) ?? []), { itemId: check.itemId, day: check.day }]);
  return rows.map((row) => ({
    id: row.id,
    listId: row.listId,
    title: row.title,
    note: row.note,
    startedAt: row.startedAt,
    finishedAt: row.finishedAt,
    checks: byRun.get(row.id) ?? [],
    snapshot: parseSnapshot(row.snapshot),
  }));
}

export function loadRun(id: string): ListRun {
  const row = db.select().from(listRuns).where(eq(listRuns.id, id)).get();
  if (!row) throw new NotFoundError("lists.runNotFound");
  return hydrateRuns([row])[0];
}

export function openRunOf(listId: string): RunRow | undefined {
  return db
    .select()
    .from(listRuns)
    .where(and(eq(listRuns.listId, listId), isNull(listRuns.finishedAt), isNull(listRuns.deletedAt)))
    .get();
}

export function snapshotFor(listId: string, runId: string): RunSnapshotGroup[] {
  const groups = db
    .select()
    .from(listGroups)
    .where(and(eq(listGroups.listId, listId), isNull(listGroups.deletedAt)))
    .all();
  const items = db
    .select()
    .from(listItems)
    .where(and(eq(listItems.listId, listId), isNull(listItems.deletedAt)))
    .all();
  const checked = new Set(
    db
      .select({ itemId: listChecks.itemId })
      .from(listChecks)
      .where(eq(listChecks.runId, runId))
      .all()
      .map((row) => row.itemId),
  );
  return buildRunSnapshot(groups, items, checked);
}

export class ListsRuns {
  upsert(userId: number, id: string, patch: RunPatch): ListRun {
    return db.transaction(() => {
      const existing = findRun(userId, id);
      if (!existing) return this.create(userId, id, patch);
      if (patch.listId !== undefined && patch.listId !== existing.listId) {
        throw new ValidationError("lists.parentImmutable");
      }
      this.applyPatch(existing, patch);
      return loadRun(id);
    });
  }

  private create(userId: number, id: string, patch: RunPatch): ListRun {
    if (exists(listRuns, id)) throw new NotFoundError("lists.runNotFound");
    if (patch.listId === undefined) throw new ValidationError("lists.createIncomplete");
    const list = activeList(userId, patch.listId);
    if (list.kind !== "checklist") throw new ValidationError("lists.runNeedsChecklist");
    if (openRunOf(list.id)) throw new ConflictError("lists.runOpen");
    const row = db
      .insert(listRuns)
      .values({
        id,
        listId: list.id,
        title: patch.title === undefined || patch.title === null ? null : cleanTitle(patch.title),
        note: cleanNote(patch.note ?? ""),
        startedAt: nowIso(),
      })
      .returning()
      .get();
    if (patch.finished) this.finish(row);
    return loadRun(id);
  }

  private applyPatch(existing: RunRow, patch: RunPatch): void {
    const changes = {
      ...(patch.title !== undefined ? { title: patch.title === null ? null : cleanTitle(patch.title) } : {}),
      ...(patch.note !== undefined ? { note: cleanNote(patch.note) } : {}),
    };
    if (Object.keys(changes).length > 0) db.update(listRuns).set(changes).where(eq(listRuns.id, existing.id)).run();
    if (patch.finished === true && existing.finishedAt === null) this.finish(existing);
    if (patch.finished === false && existing.finishedAt !== null) this.reopen(existing);
  }

  private finish(run: RunRow): void {
    db.update(listRuns)
      .set({ finishedAt: nowIso(), snapshot: JSON.stringify(snapshotFor(run.listId, run.id)) })
      .where(eq(listRuns.id, run.id))
      .run();
  }

  private reopen(run: RunRow): void {
    if (!run.deletedAt && openRunOf(run.listId)) throw new ConflictError("lists.runOpen");
    db.update(listRuns).set({ finishedAt: null, snapshot: null }).where(eq(listRuns.id, run.id)).run();
  }

  setCheck(userId: number, runId: string, input: { itemId: string; day: string; checked: boolean }): ListRun {
    return db.transaction(() => {
      const run = ownedRun(userId, runId);
      if (run.deletedAt) throw new NotFoundError("lists.runNotFound");
      if (run.finishedAt) throw new ConflictError("lists.runFinished");
      const item = activeItem(userId, input.itemId);
      if (item.listId !== run.listId) throw new ValidationError("lists.itemListMismatch");
      const group = item.groupId
        ? db.select().from(listGroups).where(eq(listGroups.id, item.groupId)).get()
        : undefined;
      const schedule = group && !group.deletedAt ? group.schedule : "always";
      const validDay = schedule === "always" ? input.day === "" : isCalendarDate(input.day);
      if (!validDay) throw new ValidationError("lists.invalidDay");
      if (input.checked) {
        db.insert(listChecks)
          .values({ runId, itemId: item.id, day: input.day, checkedAt: nowIso() })
          .onConflictDoNothing()
          .run();
      } else {
        db.delete(listChecks)
          .where(and(eq(listChecks.runId, runId), eq(listChecks.itemId, item.id), eq(listChecks.day, input.day)))
          .run();
      }
      return loadRun(runId);
    });
  }
}
