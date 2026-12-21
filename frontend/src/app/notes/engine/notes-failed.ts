import type { NotesChange, NotesItem, NotesItemMeta } from "@backend/shared/notes";
import { ApiError } from "@/lib/api/core";
import type { FailedChange } from "../store-types";
import { enqueue, type NotesQueue } from "./notes-queue";

export type ServerLookup = { found: true; item: NotesItem } | { found: false };

export async function lookupServer(fetchItem: (id: string) => Promise<NotesItem>, id: string): Promise<ServerLookup> {
  try {
    return { found: true, item: await fetchItem(id) };
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) return { found: false };
    throw error;
  }
}

export const offlineRetry =
  (retry: boolean) =>
  (error: unknown): null => {
    if (retry) return null;
    throw error;
  };

const asItem = (value: NotesItemMeta & { data: unknown }): NotesItem => value as NotesItem;

export function changeToItem(change: NotesChange, base: NotesItem | undefined, revision: number, time: number): NotesItem {
  return asItem({
    id: change.id,
    type: change.type,
    createdAt: base?.createdAt ?? change.createdAt,
    updatedAt: time,
    revision,
    seq: base?.seq ?? 0,
    context: change.context,
    subcategory: change.subcategory,
    private: change.private,
    conflict: base?.conflict ?? false,
    archivedAt: change.archivedAt,
    deletedAt: change.deletedAt,
    data: { ...change.data },
  });
}

export function findFailed(failed: readonly FailedChange[], id: string): FailedChange | undefined {
  return failed.find((f) => f.change.id === id);
}

export function withoutFailed(failed: readonly FailedChange[], id: string): readonly FailedChange[] {
  return failed.filter((f) => f.change.id !== id);
}

export function mergeFailed(
  failed: readonly FailedChange[],
  entries: readonly { change: NotesChange; error: string }[],
  time: number,
): readonly FailedChange[] {
  if (entries.length === 0) return failed;
  const ids = new Set(entries.map((e) => e.change.id));
  return [...failed.filter((f) => !ids.has(f.change.id)), ...entries.map((e) => ({ ...e, failedAt: time }))];
}

export interface FailedTarget {
  items: Map<string, NotesItem>;
  queue: NotesQueue;
}

export function settleItem(
  state: FailedTarget,
  change: NotesChange,
  server: ServerLookup | null,
  retry: boolean,
  version: number,
  time: number,
): FailedTarget {
  const items = new Map(state.items);
  const local = items.get(change.id);
  if (!retry) {
    if (server?.found) items.set(change.id, server.item);
    else items.delete(change.id);
    return { items, queue: state.queue };
  }
  const base = server ? (server.found ? server.item.revision : 0) : (local?.revision ?? change.baseRevision);
  const item = changeToItem(change, server?.found ? server.item : local, base, time);
  items.set(change.id, item);
  return { items, queue: enqueue(state.queue, item, version) };
}

export function isQueued(queue: NotesQueue, id: string): boolean {
  return queue.some((q) => q.change.id === id);
}
