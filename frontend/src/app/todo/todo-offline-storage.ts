import type { TodoSnapshot } from "@backend/types/todo";
import { isRecord, type OfflineStorage, readJson, writeJson } from "@/lib/offline-storage";
import type { OfflineView, QueuedOp } from "./offline-todo";

export const TODO_CACHE_KEY = "sbase_todo_cache_v1";
export const TODO_QUEUE_KEY = "sbase_todo_queue_v1";

function isSnapshot(value: unknown): value is TodoSnapshot {
  return (
    isRecord(value) &&
    Array.isArray(value.tasks) &&
    Array.isArray(value.categories) &&
    Array.isArray(value.projects) &&
    Array.isArray(value.recentCompleted) &&
    typeof value.completedCount === "number"
  );
}

/** The view as it was last shown, with the keys of the unsent changes it already contains. */
export interface StoredView extends OfflineView {
  changes: unknown[];
}

export function loadView(storage: OfflineStorage | null): StoredView | null {
  const data = readJson(storage, TODO_CACHE_KEY);
  if (!isRecord(data) || !isSnapshot(data.snapshot)) return null;
  return {
    snapshot: data.snapshot,
    trash: Array.isArray(data.trash) ? data.trash : [],
    changes: Array.isArray(data.changes) ? data.changes : [],
  };
}

export function saveView(storage: OfflineStorage | null, { snapshot, trash }: OfflineView, unsent: QueuedOp[]): void {
  writeJson(storage, TODO_CACHE_KEY, { snapshot, trash, changes: unsent.map((op) => op.key) });
}
