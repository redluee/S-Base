import type { InheritSource, NotesItem, NotesItemMeta, NotesType } from "@backend/shared/notes";
import type { ItemPatch, NewItemInput } from "../store-types";
import { dropChange, type NotesQueue } from "./notes-queue";

export class NotesOutdatedError extends Error {
  constructor() {
    super("notes.schemaOutdated");
    this.name = "NotesOutdatedError";
  }
}

export class NotesOfflineError extends Error {
  constructor() {
    super("notes.trash.offline");
    this.name = "NotesOfflineError";
  }
}

const BACKOFF_BASE = 2000;
const BACKOFF_MAX = 5 * 60_000;

export function backoffDelay(failures: number): number {
  return Math.min(BACKOFF_MAX, BACKOFF_BASE * 2 ** Math.max(0, failures - 1));
}

export function asItem(value: NotesItemMeta & { data: unknown }): NotesItem {
  return value as NotesItem;
}

export function newItem<T extends NotesType>(
  input: NewItemInput<T>,
  inherited: InheritSource,
  id: string,
  time: number,
): NotesItem {
  return asItem({
    id,
    type: input.type,
    createdAt: time,
    updatedAt: time,
    revision: 0,
    seq: 0,
    ...inherited,
    conflict: false,
    archivedAt: null,
    deletedAt: null,
    data: input.data,
  });
}

export function patchItem<T extends NotesType>(current: NotesItem, patch: ItemPatch<T>, time: number): NotesItem {
  return asItem({
    ...current,
    context: patch.context !== undefined ? patch.context : current.context,
    subcategory: patch.subcategory !== undefined ? patch.subcategory : current.subcategory,
    private: patch.private ?? current.private,
    updatedAt: time,
    data: { ...current.data, ...(patch.data ?? {}) },
  });
}

export interface LocalState {
  items: Map<string, NotesItem>;
  queue: NotesQueue;
}

/** Applies a server pull: queued items keep their local copy, purged ids leave the cache and the queue. */
export function applyServer(
  state: LocalState,
  incoming: readonly NotesItem[],
  purged: readonly string[],
): LocalState {
  const pending = new Set(state.queue.map((q) => q.change.id));
  const items = new Map(state.items);
  let queue = state.queue;
  for (const item of incoming) if (!pending.has(item.id)) items.set(item.id, item);
  for (const id of purged) {
    items.delete(id);
    queue = dropChange(queue, id);
  }
  return { items, queue };
}
