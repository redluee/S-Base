import { and, eq } from "drizzle-orm";
import db from "../../db/client";
import { notesImportSources, notesItems, notesVersions } from "../../db/schema";
import type { NotesChange } from "../../shared/notes";
import type { NotesImportResult } from "../../types/notes-import";
import { buildReport, type ImportPlan, type ImportSource } from "./notes-import-common";
import type { NotesSync } from "./notes-sync";

interface ImportRecord {
  sourceId: string;
  importedRevision: number | null;
}

export interface SettledPlan {
  apply: NotesChange[];
  report: NotesImportResult;
}

function deviceOf(source: ImportSource): string {
  return `import-${source}`;
}

export function loadSourceMap(userId: number, source: ImportSource): Map<string, string> {
  return new Map(loadRecords(userId, source).map((row) => [row.sourceId, row.itemId]));
}

function loadRecords(userId: number, source: ImportSource) {
  return db
    .select()
    .from(notesImportSources)
    .where(and(eq(notesImportSources.userId, userId), eq(notesImportSources.source, source)))
    .all();
}

function lastWriteWasImport(itemId: string, revision: number, source: ImportSource): boolean {
  const version = db
    .select({ deviceId: notesVersions.deviceId })
    .from(notesVersions)
    .where(and(eq(notesVersions.itemId, itemId), eq(notesVersions.revision, revision)))
    .get();
  return version?.deviceId === deviceOf(source);
}

function currentRow(userId: number, itemId: string) {
  return db
    .select({ revision: notesItems.revision, deletedAt: notesItems.deletedAt })
    .from(notesItems)
    .where(and(eq(notesItems.id, itemId), eq(notesItems.userId, userId)))
    .get();
}

export function settleImportPlan(userId: number, source: ImportSource, plan: ImportPlan): SettledPlan {
  const records = new Map<string, ImportRecord>(loadRecords(userId, source).map((row) => [row.itemId, row]));
  const apply: NotesChange[] = [];
  const existing = new Set<string>();
  const changedByUser: string[] = [];
  const removedByUser: string[] = [];
  for (const change of plan.changes) {
    const record = records.get(change.id);
    if (!record) {
      apply.push(change);
      continue;
    }
    const row = currentRow(userId, change.id);
    if (!row || row.deletedAt !== null) {
      removedByUser.push(record.sourceId);
      continue;
    }
    const untouched =
      record.importedRevision === null
        ? lastWriteWasImport(change.id, row.revision, source)
        : row.revision === record.importedRevision;
    if (!untouched) {
      changedByUser.push(record.sourceId);
      continue;
    }
    existing.add(change.id);
    apply.push(change);
  }
  const base = buildReport(apply, existing, plan.report, plan.report.dryRun);
  return { apply, report: { ...base, changedByUser, removedByUser } };
}

export function applyImportPlan(
  sync: NotesSync,
  userId: number,
  source: ImportSource,
  plan: ImportPlan,
  now: number = Date.now(),
): NotesImportResult {
  const settled = settleImportPlan(userId, source, plan);
  if (plan.report.dryRun) return settled.report;
  const deviceId = deviceOf(source);
  db.transaction(() => {
    for (const link of plan.sources) {
      db.insert(notesImportSources)
        .values({ userId, source, sourceId: link.sourceId, itemId: link.itemId, createdAt: now })
        .onConflictDoNothing()
        .run();
    }
    for (const change of settled.apply) {
      const baseRevision = currentRow(userId, change.id)?.revision ?? 0;
      const item = sync.applyServerChange(userId, { ...change, baseRevision }, deviceId);
      db.update(notesImportSources)
        .set({ importedRevision: item.revision })
        .where(
          and(
            eq(notesImportSources.userId, userId),
            eq(notesImportSources.source, source),
            eq(notesImportSources.itemId, change.id),
          ),
        )
        .run();
    }
  });
  return settled.report;
}
