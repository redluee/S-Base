import type { notesItems } from "../../db/schema/notes";
import type { NotesItem } from "../../shared/notes";

export type NotesItemRow = typeof notesItems.$inferSelect;

export function toNotesItem(row: NotesItemRow): NotesItem {
  return {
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
  } as NotesItem;
}
