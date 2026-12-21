import { and, eq } from "drizzle-orm";
import { notes } from "../context";
import db, { sqlite } from "../db/client";
import { notesImportSources } from "../db/schema";
import type { NotesItem } from "../shared/notes";
import type { NotesImportResult } from "../types/notes-import";
import { app } from "../index";
import { call } from "../test-http";
import { clearNotes } from "./notes-test-helpers";

export function clearImports(): void {
  clearNotes();
  sqlite.run("DELETE FROM notes_import_sources");
}

export async function runGsd(cookie: string, dryRun = false): Promise<NotesImportResult> {
  const res = await call(cookie, "POST", "/api/notes/import/gsd", { choices: [], dryRun });
  if (res.status !== 200) throw new Error(`gsd import answered ${res.status}`);
  return (await res.json()) as NotesImportResult;
}

export async function runObsidian(cookie: string, zip: Uint8Array, dryRun = false): Promise<NotesImportResult> {
  const form = new FormData();
  form.append("file", new File([zip], "vault.zip", { type: "application/zip" }));
  form.append("dryRun", String(dryRun));
  const res = await app.handle(
    new Request("http://localhost/api/notes/import/obsidian", {
      method: "POST",
      headers: { Cookie: cookie },
      body: form,
    }),
  );
  if (res.status !== 200) throw new Error(`obsidian import answered ${res.status}`);
  return (await res.json()) as NotesImportResult;
}

export function sourceRows(userId: number, source: "gsd" | "obsidian") {
  return db
    .select()
    .from(notesImportSources)
    .where(and(eq(notesImportSources.userId, userId), eq(notesImportSources.source, source)))
    .all();
}

export function itemIdOf(userId: number, source: "gsd" | "obsidian", sourceId: string): string {
  const row = sourceRows(userId, source).find((r) => r.sourceId === sourceId);
  if (!row) throw new Error(`no import source ${sourceId}`);
  return row.itemId;
}

export function editAsUser(userId: number, id: string, patch: Partial<NotesItem>): NotesItem {
  const item = notes.sync.get(userId, id);
  const next = { ...item, ...patch };
  return notes.sync.applyServerChange(
    userId,
    {
      id: next.id,
      type: next.type,
      baseRevision: item.revision,
      context: next.context,
      subcategory: next.subcategory,
      private: next.private,
      archivedAt: next.archivedAt,
      deletedAt: next.deletedAt,
      createdAt: next.createdAt,
      data: { ...next.data },
    },
    "phone",
  );
}
