import db, { sqlite } from "../db/client";
import { notesItems } from "../db/schema/notes";
import type { NotesContext, NotesType } from "../shared/notes";
import { notes } from "../context";
import { toNotesItem } from "../modules/notes/notes-records";

let counter = 0;

export function clearNotes(): void {
  sqlite.run("DELETE FROM notes_fts");
  sqlite.run("DELETE FROM notes_files");
  sqlite.run("DELETE FROM notes_items");
}

export function insertNote(
  userId: number,
  type: NotesType,
  data: Record<string, unknown>,
  meta: {
    context?: NotesContext | null;
    private?: boolean;
    archivedAt?: number | null;
    deletedAt?: number | null;
  } = {},
) {
  counter += 1;
  const row = db
    .insert(notesItems)
    .values({
      id: crypto.randomUUID(),
      userId,
      type,
      revision: 1,
      seq: counter,
      context: meta.context ?? null,
      private: meta.private ?? false,
      archivedAt: meta.archivedAt ?? null,
      deletedAt: meta.deletedAt ?? null,
      createdAt: 1_700_000_000_000,
      updatedAt: 1_700_000_100_000,
      data: JSON.stringify(data),
    })
    .returning()
    .get();
  const item = toNotesItem(row);
  notes.search.index(userId, item);
  return item;
}
