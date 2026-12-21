import type {
  NotesChange,
  NotesContext,
  NotesDataByType,
  NotesItem,
  NotesItemOf,
  NotesType,
} from "@backend/shared/notes";
import type { NotesVersion } from "@backend/types/notes";
import type { PendingUploadMeta } from "./engine/pending-uploads";

export type SyncState = "idle" | "syncing" | "offline" | "outdated" | "error";

export interface FailedChange {
  change: NotesChange;
  error: string;
  failedAt: number;
}

export interface NewItemInput<T extends NotesType> {
  type: T;
  data: NotesDataByType[T];
  context?: NotesContext | null;
  subcategory?: string | null;
  private?: boolean;
  id?: string;
}

export interface ItemPatch<T extends NotesType> {
  data?: Partial<NotesDataByType[T]>;
  context?: NotesContext | null;
  subcategory?: string | null;
  private?: boolean;
}

/**
 * The one entry point for all reads and writes in the notes UI. Every mutation is applied to the
 * local cache at once (optimistic), queued in IndexedDB and pushed by the sync engine.
 */
export interface NotesStore {
  ready: boolean;
  items: ReadonlyMap<string, NotesItem>;
  syncState: SyncState;
  pendingCount: number;
  failedCount: number;
  failed: readonly FailedChange[];
  lastContext: NotesContext | null;
  /** Files captured without a connection, per entry id, still waiting in IndexedDB for upload. */
  pendingUploads: ReadonlyMap<string, readonly PendingUploadMeta[]>;
  ofType<T extends NotesType>(type: T): NotesItemOf<T>[];
  get(id: string): NotesItem | undefined;
  create<T extends NotesType>(input: NewItemInput<T>): NotesItemOf<T>;
  update<T extends NotesType>(item: NotesItemOf<T>, patch: ItemPatch<T>): void;
  archive(item: NotesItem): void;
  unarchive(item: NotesItem): void;
  remove(item: NotesItem): void;
  restore(item: NotesItem): void;
  /** Removes the item with all versions and files on the server. Needs a connection; rejects offline. */
  purge(item: NotesItem): Promise<void>;
  versions(id: string): Promise<NotesVersion[]>;
  resolveConflict(id: string, revision: number): Promise<void>;
  searchLocal(query: string): NotesItem[];
  setLastContext(context: NotesContext | null): void;
  syncNow(): Promise<void>;
  /** Re-queues a rejected change on top of the current server revision. */
  retryFailed(id: string): Promise<void>;
  /** Drops a rejected change; the item reverts to the server state unless a newer local change is queued. */
  discardFailed(id: string): Promise<void>;
  /** Keeps files for an entry on this device and attaches them once they are uploaded. */
  queueUploads(entryId: string, files: readonly File[]): Promise<void>;
  /** Removes a queued file from this device, e.g. one the server refused. */
  discardUpload(id: string): Promise<void>;
}
