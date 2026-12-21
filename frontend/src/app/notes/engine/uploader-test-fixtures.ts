import type { Attachment, NotesItem } from "@backend/shared/notes";
import type { NotesFileResult } from "@backend/types/notes";

export function entry(id: string, deletedAt: number | null = null, attachments: Attachment[] = []): NotesItem {
  return {
    id,
    type: "entry",
    createdAt: 1,
    updatedAt: 1,
    revision: 1,
    seq: 1,
    context: null,
    subcategory: null,
    private: false,
    conflict: false,
    archivedAt: null,
    deletedAt,
    data: { text: "Foto", attachments, home: null, topics: [], pinned: false, journal: false },
  } as NotesItem;
}

export const result = (name: string): NotesFileResult => ({
  url: `/uploads/notes/${name}`,
  hash: `hash-${name}`,
  size: 3,
  name,
  mime: "image/jpeg",
  existing: false,
});

export const photo = (name: string) => new File([new Uint8Array([1, 2, 3])], name, { type: "image/jpeg" });
