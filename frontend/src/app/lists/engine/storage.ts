import type { ListsData } from "./data";
import type { QueuedOp } from "./ops";

export const LISTS_CACHE_KEY = "sbase_lists_cache_v1";
export const LISTS_QUEUE_KEY = "sbase_lists_queue_v1";

export interface ListsStorage {
  get(key: string): string | null;
  set(key: string, value: string): void;
  remove(key: string): void;
}

export function browserStorage(userId: number): ListsStorage | null {
  if (typeof window === "undefined") return null;
  try {
    const storage = window.localStorage;
    const scoped = (key: string) => `${key}_${userId}`;
    return {
      get: (key) => storage.getItem(scoped(key)),
      set: (key, value) => storage.setItem(scoped(key), value),
      remove: (key) => storage.removeItem(scoped(key)),
    };
  } catch {
    return null;
  }
}

export function memoryStorage(): ListsStorage {
  const map = new Map<string, string>();
  return {
    get: (key) => map.get(key) ?? null,
    set: (key, value) => void map.set(key, value),
    remove: (key) => void map.delete(key),
  };
}

function read(storage: ListsStorage | null, key: string): unknown {
  try {
    const raw = storage?.get(key);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

const isRecord = (value: unknown): value is Record<string, unknown> => typeof value === "object" && value !== null;

export function loadData(storage: ListsStorage | null): ListsData | null {
  const data = read(storage, LISTS_CACHE_KEY);
  if (!isRecord(data)) return null;
  const { lists, groups, items, runs } = data;
  if (!Array.isArray(lists) || !Array.isArray(groups) || !Array.isArray(items) || !Array.isArray(runs)) return null;
  return { lists, groups, items, runs };
}

export function saveData(storage: ListsStorage | null, data: ListsData): void {
  try {
    storage?.set(LISTS_CACHE_KEY, JSON.stringify(data));
  } catch {}
}

export function loadQueue(storage: ListsStorage | null): QueuedOp[] {
  const data = read(storage, LISTS_QUEUE_KEY);
  return isRecord(data) && Array.isArray(data.ops) ? data.ops : [];
}

export function saveQueue(storage: ListsStorage | null, ops: QueuedOp[]): void {
  try {
    if (ops.length === 0) storage?.remove(LISTS_QUEUE_KEY);
    else storage?.set(LISTS_QUEUE_KEY, JSON.stringify({ ops }));
  } catch {}
}

export function clearStorage(storage: ListsStorage | null): void {
  try {
    storage?.remove(LISTS_CACHE_KEY);
    storage?.remove(LISTS_QUEUE_KEY);
  } catch {}
}
