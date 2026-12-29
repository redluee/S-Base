export interface OfflineStorage {
  get(key: string): string | null;
  set(key: string, value: string): void;
  remove(key: string): void;
}

/** The storage of this device, apart for every user who logs in on it. */
export function browserStorage(userId: number): OfflineStorage | null {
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

export function memoryStorage(): OfflineStorage {
  const map = new Map<string, string>();
  return {
    get: (key) => map.get(key) ?? null,
    set: (key, value) => void map.set(key, value),
    remove: (key) => void map.delete(key),
  };
}

export const isRecord = (value: unknown): value is Record<string, unknown> =>
  typeof value === "object" && value !== null;

export function readJson(storage: OfflineStorage | null, key: string): unknown {
  try {
    const raw = storage?.get(key);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

/** A full or blocked storage may not stop the app: the change is still in memory and on its way to the server. */
export function writeJson(storage: OfflineStorage | null, key: string, value: unknown): boolean {
  try {
    storage?.set(key, JSON.stringify(value));
    return storage !== null;
  } catch {
    return false;
  }
}

export function removeKey(storage: OfflineStorage | null, key: string): void {
  try {
    storage?.remove(key);
  } catch {}
}
