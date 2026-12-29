import { isRecord, type OfflineStorage, readJson, writeJson } from "@/lib/offline-storage";
import type { ListsData } from "./data";

export const LISTS_CACHE_KEY = "sbase_lists_cache_v1";
export const LISTS_QUEUE_KEY = "sbase_lists_queue_v1";

export function loadData(storage: OfflineStorage | null): ListsData | null {
  const data = readJson(storage, LISTS_CACHE_KEY);
  if (!isRecord(data)) return null;
  const { lists, groups, items, runs } = data;
  if (!Array.isArray(lists) || !Array.isArray(groups) || !Array.isArray(items) || !Array.isArray(runs)) return null;
  return { lists, groups, items, runs };
}

export function saveData(storage: OfflineStorage | null, data: ListsData): void {
  writeJson(storage, LISTS_CACHE_KEY, data);
}
