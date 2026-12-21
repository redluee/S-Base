import { isPendingUpload, type PendingUpload } from "./pending-uploads";

export interface PendingUploadStorage {
  all(): Promise<PendingUpload[]>;
  put(upload: PendingUpload): Promise<void>;
  remove(id: string): Promise<void>;
}

const STORE = "uploads";

export function memoryUploadStorage(initial: PendingUpload[] = []): PendingUploadStorage & {
  current: () => PendingUpload[];
} {
  const stored = new Map(initial.map((u) => [u.id, u]));
  return {
    all: async () => [...stored.values()],
    put: async (upload) => {
      stored.set(upload.id, upload);
    },
    remove: async (id) => {
      stored.delete(id);
    },
    current: () => [...stored.values()],
  };
}

function openDb(name: string): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open(name, 1);
    request.onupgradeneeded = () => request.result.createObjectStore(STORE, { keyPath: "id" });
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

export function indexedDbUploadStorage(scope: number | string): PendingUploadStorage | null {
  if (typeof indexedDB === "undefined") return null;
  let db: Promise<IDBDatabase> | null = null;
  const connect = () => {
    db ??= openDb(`sbase_notes_uploads_${scope}`);
    return db;
  };
  return {
    all: async () => {
      const rows: unknown[] = await run(await connect(), "readonly", (store) => store.getAll());
      return rows.filter(isPendingUpload);
    },
    put: async (upload) => {
      await run(await connect(), "readwrite", (store) => store.put(upload));
    },
    remove: async (id) => {
      await run(await connect(), "readwrite", (store) => store.delete(id));
    },
  };
}
