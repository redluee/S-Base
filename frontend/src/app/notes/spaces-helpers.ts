import type { NotesContext, NotesItem, NotesItemOf } from "@backend/shared/notes";
import { isVisible } from "./timeline-helpers";

export type ContextFilter = NotesContext | null;

export interface SpaceRow {
  id: string;
  name: string;
  contexts: (NotesContext | null)[];
}

type Named = "person" | "list" | "page" | "topic";

function nameOf(item: NotesItem): string {
  switch (item.type) {
    case "page":
      return item.data.title;
    case "person":
    case "list":
    case "topic":
      return item.data.name;
    default:
      return "";
  }
}

export function spaceRows(items: Iterable<NotesItem>, type: Named, filter: ContextFilter): SpaceRow[] {
  const rows: SpaceRow[] = [];
  for (const item of items) {
    if (item.type !== type || !isVisible(item)) continue;
    const contexts: (NotesContext | null)[] =
      item.type === "person" && item.data.contexts.length > 0 ? item.data.contexts : [item.context];
    if (filter !== null && !contexts.includes(filter)) continue;
    rows.push({ id: item.id, name: nameOf(item), contexts });
  }
  return rows.sort((a, b) => a.name.localeCompare(b.name) || a.id.localeCompare(b.id));
}

export function entriesForPerson(items: Iterable<NotesItem>, personId: string): NotesItemOf<"entry">[] {
  const out: NotesItemOf<"entry">[] = [];
  for (const item of items) {
    if (item.type === "entry" && isVisible(item) && item.data.home?.type === "person" && item.data.home.id === personId)
      out.push(item);
  }
  return out.sort((a, b) => b.createdAt - a.createdAt);
}

export function meetingsForPerson(items: Iterable<NotesItem>, personId: string): NotesItemOf<"meeting">[] {
  const out: NotesItemOf<"meeting">[] = [];
  for (const item of items) {
    if (item.type === "meeting" && isVisible(item) && item.data.personIds.includes(personId)) out.push(item);
  }
  return out.sort((a, b) => (b.data.startsAt ?? "").localeCompare(a.data.startsAt ?? "") || b.createdAt - a.createdAt);
}

export function splitListItems(
  items: Iterable<NotesItem>,
  listId: string,
): { open: NotesItemOf<"listItem">[]; done: NotesItemOf<"listItem">[] } {
  const open: NotesItemOf<"listItem">[] = [];
  const done: NotesItemOf<"listItem">[] = [];
  for (const item of items) {
    if (item.type !== "listItem" || !isVisible(item) || item.data.listId !== listId) continue;
    (item.data.doneAt === null ? open : done).push(item);
  }
  open.sort((a, b) => a.createdAt - b.createdAt || a.seq - b.seq);
  done.sort((a, b) => (b.data.doneAt ?? 0) - (a.data.doneAt ?? 0));
  return { open, done };
}

export function normalizeUrl(raw: string): string | null {
  const value = raw.trim();
  if (!value) return null;
  const withScheme = /^https?:\/\//i.test(value) ? value : `https://${value}`;
  try {
    return new URL(withScheme).href;
  } catch {
    return null;
  }
}
