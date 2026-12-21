import {
  NOTES_SCHEMA_VERSION,
  type NotesContext,
  type NotesItem,
  type NotesItemMeta,
  type NotesItemOf,
  type NotesType,
  SYNC_BATCH_MAX,
} from "@backend/shared/notes";
import type { NotesSyncRequest, NotesSyncResponse, NotesVersion } from "@backend/types/notes";
import { ApiError } from "@/lib/api/core";
import type { FailedChange, ItemPatch, NewItemInput, SyncState } from "../store-types";
import { findFailed, lookupServer, isQueued, mergeFailed, offlineRetry, settleItem, withoutFailed } from "./notes-failed";
import { resolveInheritance, searchItems } from "./notes-local";
import { dropChange, enqueue, type NotesQueue, rejectedChanges, settle } from "./notes-queue";
import type { NotesPersistence, PersistedNotes } from "./notes-storage";

export interface NotesEngineApi {
  sync(body: NotesSyncRequest): Promise<NotesSyncResponse>;
  item(id: string): Promise<NotesItem>;
  versions(id: string): Promise<NotesVersion[]>;
  resolve(id: string, revision: number, deviceId: string): Promise<NotesItem>;
}

export interface NotesEngineOptions {
  api: NotesEngineApi;
  persistence: NotesPersistence | null;
  isOnline?: () => boolean;
  now?: () => number;
  uuid?: () => string;
}

export interface NotesSnapshot {
  ready: boolean;
  items: ReadonlyMap<string, NotesItem>;
  syncState: SyncState;
  pendingCount: number;
  failedCount: number;
  failed: readonly FailedChange[];
  lastContext: NotesContext | null;
}

export class NotesOutdatedError extends Error {
  constructor() {
    super("notes.schemaOutdated");
    this.name = "NotesOutdatedError";
  }
}

const MAX_ROUNDS = 20;
const BACKOFF_BASE = 2000;
const BACKOFF_MAX = 5 * 60_000;

export function backoffDelay(failures: number): number {
  return Math.min(BACKOFF_MAX, BACKOFF_BASE * 2 ** Math.max(0, failures - 1));
}

function asItem(value: NotesItemMeta & { data: unknown }): NotesItem {
  return value as NotesItem;
}

export function createNotesEngine(options: NotesEngineOptions) {
  const { api, persistence } = options;
  const isOnline = options.isOnline ?? (() => true);
  const now = options.now ?? (() => Date.now());
  const uuid = options.uuid ?? (() => crypto.randomUUID());

  let items = new Map<string, NotesItem>();
  let queue: NotesQueue = [];
  let failed: readonly FailedChange[] = [];
  let seq = 0;
  let deviceId = "";
  let version = 0;
  let failures = 0;
  let nextAttempt = 0;
  let running: Promise<void> | null = null;
  let snapshot: NotesSnapshot = {
    ready: false,
    items,
    syncState: "idle",
    pendingCount: 0,
    failedCount: 0,
    failed,
    lastContext: null,
  };
  const listeners = new Set<() => void>();

  const publish = (patch: Partial<NotesSnapshot> = {}) => {
    snapshot = { ...snapshot, items, pendingCount: queue.length, failed, failedCount: failed.length, ...patch };
    for (const listener of listeners) listener();
  };

  const persisted = (): PersistedNotes => ({
    deviceId,
    seq,
    items: [...items.values()],
    queue: [...queue],
    failed: [...failed],
    lastContext: snapshot.lastContext,
  });

  const persist = () => persistence?.save(persisted()) ?? Promise.resolve();

  async function load(): Promise<void> {
    const stored = await persistence?.load();
    deviceId = stored?.deviceId || uuid();
    seq = stored?.seq ?? 0;
    queue = stored?.queue ?? [];
    failed = stored?.failed ?? [];
    version = queue.reduce((max, q) => Math.max(max, q.version), 0);
    items = new Map((stored?.items ?? []).map((item) => [item.id, item]));
    publish({ ready: true, lastContext: stored?.lastContext ?? null });
    if (!stored) await persist();
  }

  function guard() {
    if (snapshot.syncState === "outdated") throw new NotesOutdatedError();
  }

  function write(item: NotesItem) {
    guard();
    items = new Map(items).set(item.id, item);
    version += 1;
    queue = enqueue(queue, item, version);
    publish();
    void persist();
  }

  function create<T extends NotesType>(input: NewItemInput<T>): NotesItemOf<T> {
    guard();
    const time = now();
    const inherited = resolveInheritance(input, (id) => items.get(id), snapshot.lastContext);
    const created = asItem({
      id: input.id ?? uuid(),
      type: input.type,
      createdAt: time,
      updatedAt: time,
      revision: 0,
      seq: 0,
      ...inherited,
      conflict: false,
      archivedAt: null,
      deletedAt: null,
      data: input.data,
    });
    write(created);
    return created as NotesItemOf<T>;
  }

  function update<T extends NotesType>(item: NotesItemOf<T>, patch: ItemPatch<T>): void {
    const current: NotesItem = items.get(item.id) ?? (item as NotesItem);
    write(
      asItem({
        ...current,
        context: patch.context !== undefined ? patch.context : current.context,
        subcategory: patch.subcategory !== undefined ? patch.subcategory : current.subcategory,
        private: patch.private ?? current.private,
        updatedAt: now(),
        data: { ...current.data, ...(patch.data ?? {}) },
      }),
    );
  }

  function mark(item: NotesItem, fields: Partial<Pick<NotesItem, "archivedAt" | "deletedAt">>) {
    const current = items.get(item.id) ?? item;
    write(asItem({ ...current, ...fields, updatedAt: now() }));
  }

  function applyServer(incoming: readonly NotesItem[], purged: readonly string[]) {
    const pending = new Set(queue.map((q) => q.change.id));
    const next = new Map(items);
    for (const item of incoming) if (!pending.has(item.id)) next.set(item.id, item);
    for (const id of purged) {
      next.delete(id);
      queue = dropChange(queue, id);
    }
    items = next;
  }

  function fail(error: unknown): void {
    if (error instanceof ApiError && error.key === "notes.schemaOutdated") {
      publish({ syncState: "outdated" });
      return;
    }
    if (error instanceof ApiError && error.key === "notes.invalidItem" && typeof error.data?.id === "string") {
      const id = error.data.id;
      const entry = queue.find((q) => q.change.id === id);
      if (entry) addFailed([{ change: entry.change, error: error.key }]);
      queue = dropChange(queue, id);
      void persist();
    }
    failures += 1;
    nextAttempt = now() + backoffDelay(failures);
    const transient = !(error instanceof ApiError) || error.status >= 500 || error.status === 429;
    publish({ syncState: transient && !isOnline() ? "offline" : "error" });
  }

  function addFailed(entries: readonly { change: FailedChange["change"]; error: string }[]) {
    failed = mergeFailed(failed, entries, now());
  }

  async function round(): Promise<boolean> {
    const sent = queue.slice(0, SYNC_BATCH_MAX);
    const response = await api.sync({
      deviceId,
      schemaVersion: NOTES_SCHEMA_VERSION,
      since: seq,
      changes: sent.map((q) => q.change),
    });
    if (response.schemaVersion > NOTES_SCHEMA_VERSION) {
      publish({ syncState: "outdated" });
    }
    addFailed(rejectedChanges(sent, queue, response.results));
    queue = settle(queue, sent, response.results);
    applyServer(response.items, response.purged ?? []);
    seq = response.seq;
    await persist();
    publish();
    return response.more || queue.length > 0;
  }

  async function runSync(force: boolean): Promise<void> {
    if (snapshot.syncState === "outdated" && queue.length > 0) return;
    if (!isOnline()) return publish({ syncState: "offline" });
    if (!force && now() < nextAttempt) return;
    publish({ syncState: "syncing" });
    try {
      for (let i = 0; i < MAX_ROUNDS && (await round()); i += 1) {
        if (snapshot.syncState === "outdated") return;
      }
      failures = 0;
      nextAttempt = 0;
      if (snapshot.syncState !== "outdated") publish({ syncState: "idle" });
    } catch (error) {
      fail(error);
    }
  }

  function sync(force = true): Promise<void> {
    running ??= runSync(force).finally(() => {
      running = null;
    });
    return running;
  }

  async function resolveConflict(id: string, revision: number): Promise<void> {
    guard();
    const resolved = await api.resolve(id, revision, deviceId);
    if (!queue.some((q) => q.change.id === id)) {
      items = new Map(items).set(id, resolved);
      publish();
      await persist();
    }
    await sync();
  }

  async function settleFailed(id: string, retry: boolean): Promise<void> {
    guard();
    const server = isQueued(queue, id) ? null : await lookupServer(api.item, id).catch(offlineRetry(retry));
    const entry = findFailed(failed, id);
    if (!entry) return;
    failed = withoutFailed(failed, id);
    if (!isQueued(queue, id)) ({ items, queue } = settleItem({ items, queue }, entry.change, server, retry, ++version, now()));
    publish();
    await persist();
    if (retry) void sync();
  }

  return {
    load,
    retryFailed: (id: string) => settleFailed(id, true),
    discardFailed: (id: string) => settleFailed(id, false),
    sync,
    create,
    update,
    archive: (item: NotesItem) => mark(item, { archivedAt: now() }),
    unarchive: (item: NotesItem) => mark(item, { archivedAt: null }),
    remove: (item: NotesItem) => mark(item, { deletedAt: now() }),
    restore: (item: NotesItem) => mark(item, { deletedAt: null }),
    versions: (id: string) => api.versions(id),
    resolveConflict,
    searchLocal: (query: string) => searchItems(items.values(), query),
    setLastContext(context: NotesContext | null) {
      publish({ lastContext: context });
      void persist();
    },
    refreshStatus() {
      if (!isOnline()) publish({ syncState: "offline" });
    },
    subscribe(listener: () => void) {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    getSnapshot: () => snapshot,
    getDeviceId: () => deviceId,
    getQueue: () => queue,
    getSeq: () => seq,
  };
}

export type NotesEngine = ReturnType<typeof createNotesEngine>;
