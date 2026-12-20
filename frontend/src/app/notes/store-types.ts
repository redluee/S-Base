import type { NotesContext, NotesDataByType, NotesItem, NotesItemOf, NotesType } from "@backend/shared/notes";
import type { NotesVersion } from "@backend/types/notes";

export type SyncState = "idle" | "syncing" | "offline" | "outdated" | "error";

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
  lastContext: NotesContext | null;
  ofType<T extends NotesType>(type: T): NotesItemOf<T>[];
  get(id: string): NotesItem | undefined;
  create<T extends NotesType>(input: NewItemInput<T>): NotesItemOf<T>;
  update<T extends NotesType>(item: NotesItemOf<T>, patch: ItemPatch<T>): void;
  archive(item: NotesItem): void;
  unarchive(item: NotesItem): void;
  remove(item: NotesItem): void;
  restore(item: NotesItem): void;
  versions(id: string): Promise<NotesVersion[]>;
  resolveConflict(id: string, revision: number): Promise<void>;
  searchLocal(query: string): NotesItem[];
  setLastContext(context: NotesContext | null): void;
  syncNow(): Promise<void>;
}
