import type { NotesDataByType, NotesItem, NotesItemOf, NotesType } from "@backend/shared/notes";

let counter = 0;

export function makeItem<T extends NotesType>(
  type: T,
  data: NotesDataByType[T],
  meta: Partial<Omit<NotesItemOf<T>, "type" | "data">> = {},
): NotesItemOf<T> {
  counter += 1;
  return {
    id: `id-${counter}`,
    type,
    createdAt: 1_000,
    updatedAt: 1_000,
    revision: 1,
    seq: counter,
    context: null,
    subcategory: null,
    private: false,
    conflict: false,
    archivedAt: null,
    deletedAt: null,
    ...meta,
    data,
  } as NotesItemOf<T>;
}

export const entry = (text: string, meta: Partial<NotesItemOf<"entry">> = {}, home: string | null = null) =>
  makeItem("entry", { text, attachments: [], home: home ? { type: "project", id: home } : null, topics: [], pinned: false, journal: false }, meta);

export const task = (title: string, projectId: string | null, position: string, meta: Partial<NotesItemOf<"task">> = {}, doneAt: number | null = null) =>
  makeItem("task", { title, notes: "", projectId, position, dueDate: null, doneAt, sourceEntryId: null, sourceMeetingId: null }, meta);

export const project = (name: string, meta: Partial<NotesItemOf<"project">> = {}, pinnedFilter = false) =>
  makeItem("project", { name, goal: "", status: "active", startDate: null, endDate: null, pinnedFilter }, meta);

export const toMap = (items: NotesItem[]) => new Map(items.map((i) => [i.id, i]));
