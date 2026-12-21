import type { NotesChange, NotesItem } from "@backend/shared/notes";
import type { NotesChangeResult } from "@backend/types/notes";

export interface QueuedChange {
  change: NotesChange;
  version: number;
}

export type NotesQueue = readonly QueuedChange[];

export function itemToChange(item: NotesItem, baseRevision: number): NotesChange {
  return {
    id: item.id,
    type: item.type,
    baseRevision,
    context: item.context,
    subcategory: item.subcategory,
    private: item.private,
    archivedAt: item.archivedAt,
    deletedAt: item.deletedAt,
    createdAt: item.createdAt,
    data: { ...item.data },
  };
}

export function enqueue(queue: NotesQueue, item: NotesItem, version: number): NotesQueue {
  const index = queue.findIndex((q) => q.change.id === item.id);
  if (index === -1) return [...queue, { change: itemToChange(item, item.revision), version }];
  const base = queue[index].change.baseRevision;
  const next = [...queue];
  next[index] = { change: itemToChange(item, base), version };
  return next;
}

const REBASED: ReadonlySet<NotesChangeResult["status"]> = new Set(["accepted", "conflict"]);

export function settle(queue: NotesQueue, sent: NotesQueue, results: readonly NotesChangeResult[]): NotesQueue {
  const sentVersion = new Map(sent.map((q) => [q.change.id, q.version]));
  const byId = new Map(results.map((r) => [r.id, r]));
  const next: QueuedChange[] = [];
  for (const entry of queue) {
    const version = sentVersion.get(entry.change.id);
    const result = byId.get(entry.change.id);
    if (version === undefined || result === undefined) {
      next.push(entry);
    } else if (entry.version !== version) {
      const baseRevision = REBASED.has(result.status) ? result.revision : entry.change.baseRevision;
      next.push({ ...entry, change: { ...entry.change, baseRevision } });
    }
  }
  return next;
}

export function rejectedChanges(
  sent: NotesQueue,
  queue: NotesQueue,
  results: readonly NotesChangeResult[],
): { change: QueuedChange["change"]; error: string }[] {
  const current = new Map(queue.map((q) => [q.change.id, q.version]));
  const sentById = new Map(sent.map((q) => [q.change.id, q]));
  return results.flatMap((result) => {
    const entry = sentById.get(result.id);
    if (result.status !== "rejected" || !entry || current.get(result.id) !== entry.version) return [];
    return [{ change: entry.change, error: result.error ?? "notes.invalidItem" }];
  });
}

export function dropChange(queue: NotesQueue, id: string): NotesQueue {
  return queue.filter((q) => q.change.id !== id);
}
