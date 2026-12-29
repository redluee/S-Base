import type { TodoSnapshot } from "@backend/types/todo";
import { isRecord, type OfflineStorage, readJson, writeJson } from "@/lib/offline-storage";
import type { OfflineView } from "./offline-todo";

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

export function loadView(storage: OfflineStorage | null): OfflineView | null {
  const data = readJson(storage, TODO_CACHE_KEY);
  if (!isRecord(data) || !isSnapshot(data.snapshot)) return null;
  return { snapshot: data.snapshot, trash: Array.isArray(data.trash) ? data.trash : [] };
}

export function saveView(storage: OfflineStorage | null, view: OfflineView): void {
  writeJson(storage, TODO_CACHE_KEY, view);
}
