import { itemTitle, NOTES_TYPES, type NotesItem, type NotesType, TRASH_DAYS } from "@backend/shared/notes";

const DAY = 86_400_000;

export interface TypeGroup {
  type: NotesType;
  items: NotesItem[];
}

export function archivedGroups(items: Iterable<NotesItem>): TypeGroup[] {
  const byType = new Map<NotesType, NotesItem[]>();
  for (const item of items) {
    if (item.archivedAt === null || item.deletedAt !== null) continue;
    byType.set(item.type, [...(byType.get(item.type) ?? []), item]);
  }
  return NOTES_TYPES.flatMap((type) => {
    const list = byType.get(type);
    if (!list) return [];
    return [{ type, items: list.sort((a, b) => (b.archivedAt ?? 0) - (a.archivedAt ?? 0)) }];
  });
}

export function trashedItems(items: Iterable<NotesItem>): NotesItem[] {
  return [...items].filter((i) => i.deletedAt !== null).sort((a, b) => (b.deletedAt ?? 0) - (a.deletedAt ?? 0));
}

export function daysLeft(item: Pick<NotesItem, "deletedAt">, now: number = Date.now()): number {
  if (item.deletedAt === null) return TRASH_DAYS;
  return Math.max(0, Math.ceil((item.deletedAt + TRASH_DAYS * DAY - now) / DAY));
}

export function titleOf(item: NotesItem, fallback: string): string {
  return itemTitle(item).trim() || fallback;
}
