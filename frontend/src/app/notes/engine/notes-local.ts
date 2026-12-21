import {
  inheritFrom,
  type InheritSource,
  itemBody,
  itemTitle,
  type NotesContext,
  type NotesItem,
  type NotesItemOf,
  type NotesType,
} from "@backend/shared/notes";

export function normalize(text: string): string {
  return text.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase();
}

export function searchItems(items: Iterable<NotesItem>, query: string): NotesItem[] {
  const terms = normalize(query).split(/\s+/).filter(Boolean);
  if (terms.length === 0) return [];
  const hits: NotesItem[] = [];
  for (const item of items) {
    if (item.deletedAt !== null) continue;
    const haystack = normalize(`${itemTitle(item)}\n${itemBody(item)}`);
    if (terms.every((term) => haystack.includes(term))) hits.push(item);
  }
  return hits.sort((a, b) => b.updatedAt - a.updatedAt);
}

const INHERITING: readonly NotesType[] = ["task", "entry", "page", "listItem"];

export function parentIdOf(type: NotesType, data: object): string | null {
  if (!INHERITING.includes(type)) return null;
  const record = data as Record<string, unknown>;
  if (type === "listItem" && typeof record.listId === "string") return record.listId;
  if (type === "entry") {
    const home = record.home as { id?: unknown } | null | undefined;
    return home && typeof home.id === "string" ? home.id : null;
  }
  return typeof record.projectId === "string" ? record.projectId : null;
}

export interface InheritInput {
  type: NotesType;
  data: object;
  context?: NotesContext | null;
  subcategory?: string | null;
  private?: boolean;
}

export function resolveInheritance(
  input: InheritInput,
  lookup: (id: string) => NotesItem | undefined,
  lastContext: NotesContext | null,
): InheritSource {
  const parentId = parentIdOf(input.type, input.data);
  const parent = parentId ? (lookup(parentId) ?? null) : null;
  const journal = input.type === "entry" && (input.data as { journal?: unknown }).journal === true;
  const base = inheritFrom(parent, { context: lastContext, subcategory: null, private: journal });
  const context = input.context !== undefined ? input.context : base.context;
  const subcategory =
    input.subcategory !== undefined ? input.subcategory : input.context !== undefined ? null : base.subcategory;
  return { context, subcategory, private: input.private ?? base.private };
}

export function itemsOfType<T extends NotesType>(items: ReadonlyMap<string, NotesItem>, type: T): NotesItemOf<T>[] {
  const out: NotesItemOf<T>[] = [];
  for (const item of items.values()) if (item.type === type) out.push(item as NotesItemOf<T>);
  return out;
}
