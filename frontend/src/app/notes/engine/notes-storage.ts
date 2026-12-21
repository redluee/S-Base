import type { NotesContext, NotesItem } from "@backend/shared/notes";
import type { FailedChange } from "../store-types";
import type { QueuedChange } from "./notes-queue";

export interface PersistedNotes {
  deviceId: string;
  seq: number;
  items: NotesItem[];
  queue: QueuedChange[];
  failed?: FailedChange[];
  lastContext: NotesContext | null;
}

export interface NotesPersistence {
  load(): Promise<PersistedNotes | null>;
  save(state: PersistedNotes): Promise<void>;
}

const STORE = "state";
const KEY = "notes";

function isPersisted(value: unknown): value is PersistedNotes {
  if (typeof value !== "object" || value === null) return false;
  const v = value as Record<string, unknown>;
  return (
    typeof v.deviceId === "string" && typeof v.seq === "number" && Array.isArray(v.items) && Array.isArray(v.queue)
  );
}

export function memoryPersistence(initial: PersistedNotes | null = null): NotesPersistence & {
  current: () => PersistedNotes | null;
} {
  let stored = initial ? structuredClone(initial) : null;
  return {
    load: async () => (stored ? structuredClone(stored) : null),
    save: async (state) => {
      stored = structuredClone(state);
    },
    current: () => stored,
  };
}

function openDb(name: string): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open(name, 1);
    request.onupgradeneeded = () => request.result.createObjectStore(STORE);
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}

function run<T>(db: IDBDatabase, mode: IDBTransactionMode, action: (store: IDBObjectStore) => IDBRequest<T>) {
  return new Promise<T>((resolve, reject) => {
    const request = action(db.transaction(STORE, mode).objectStore(STORE));
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}

export function indexedDbPersistence(scope: number | string): NotesPersistence | null {
  if (typeof indexedDB === "undefined") return null;
  let db: Promise<IDBDatabase> | null = null;
  const connect = () => {
    db ??= openDb(`sbase_notes_${scope}`);
    return db;
  };
  return {
    load: async () => {
      try {
        const value = await run(await connect(), "readonly", (store) => store.get(KEY));
        return isPersisted(value) ? value : null;
      } catch {
        return null;
      }
    },
    save: async (state) => {
      try {
        await run(await connect(), "readwrite", (store) => store.put(state, KEY));
      } catch {}
    },
  };
}
