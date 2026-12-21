"use client";

import { useMemo, useSyncExternalStore } from "react";
import type { NotesContext, NotesItem, NotesItemOf, NotesType } from "@backend/shared/notes";
import type { NotesVersion } from "@backend/types/notes";
import type { ItemPatch, NewItemInput, NotesStore } from "./store-types";

interface MemoryState {
  items: Map<string, NotesItem>;
  lastContext: NotesContext | null;
}

export interface MemoryNotes {
  getState(): MemoryState;
  subscribe(listener: () => void): () => void;
  store(): NotesStore;
}

const newId = () =>
  typeof crypto !== "undefined" && "randomUUID" in crypto
    ? crypto.randomUUID()
    : `${Date.now().toString(36)}-${Math.random().toString(36).slice(2)}`;

export function createMemoryNotes(initial: NotesItem[] = []): MemoryNotes {
  let state: MemoryState = { items: new Map(initial.map((i) => [i.id, i])), lastContext: null };
  const listeners = new Set<() => void>();
  let seq = initial.reduce((max, i) => Math.max(max, i.seq), 0);
  let cached: NotesStore | null = null;
  const history = new Map<string, NotesItem[]>(initial.map((i) => [i.id, [i]]));

  const commit = (next: MemoryState) => {
    state = next;
    cached = null;
    for (const listener of listeners) listener();
  };
  const put = (item: NotesItem) => {
    const items = new Map(state.items);
    items.set(item.id, item);
    history.set(item.id, [...(history.get(item.id) ?? []), item]);
    commit({ ...state, items });
  };
  const touch = (item: NotesItem, change: Partial<NotesItem>): NotesItem =>
    ({ ...item, ...change, updatedAt: Date.now(), revision: item.revision + 1, seq: ++seq }) as NotesItem;

  const build = (): NotesStore => ({
    ready: true,
    items: state.items,
    syncState: "idle",
    pendingCount: 0,
    failedCount: 0,
    failed: [],
    lastContext: state.lastContext,
    pendingUploads: new Map(),
    ofType<T extends NotesType>(type: T) {
      return [...state.items.values()].filter((i) => i.type === type) as unknown as NotesItemOf<T>[];
    },
    get: (id) => state.items.get(id),
    create<T extends NotesType>(input: NewItemInput<T>) {
      const now = Date.now();
      const item = {
        id: input.id ?? newId(),
        type: input.type,
        createdAt: now,
        updatedAt: now,
        revision: 1,
        seq: ++seq,
        context: input.context ?? null,
        subcategory: input.subcategory ?? null,
        private: input.private ?? false,
        conflict: false,
        archivedAt: null,
        deletedAt: null,
        data: input.data,
      } as NotesItemOf<T>;
      put(item as unknown as NotesItem);
      return item;
    },
    update(item, patch: ItemPatch<NotesType>) {
      const current = state.items.get(item.id) ?? (item as unknown as NotesItem);
      const { data, ...meta } = patch;
      put(touch(current, { ...meta, data: { ...current.data, ...data } } as Partial<NotesItem>));
    },
    archive: (item) => put(touch(item, { archivedAt: Date.now() })),
    unarchive: (item) => put(touch(item, { archivedAt: null })),
    remove: (item) => put(touch(item, { deletedAt: Date.now() })),
    restore: (item) => put(touch(item, { deletedAt: null })),
    async purge(item) {
      const items = new Map(state.items);
      items.delete(item.id);
      history.delete(item.id);
      commit({ ...state, items });
    },
    async versions(id): Promise<NotesVersion[]> {
      return (history.get(id) ?? []).map((item) => ({
        revision: item.revision,
        baseRevision: item.revision - 1,
        deviceId: "memory",
        conflict: item.conflict,
        createdAt: item.updatedAt,
        item,
      }));
    },
    async resolveConflict(id) {
      const item = state.items.get(id);
      if (item) put(touch(item, { conflict: false }));
    },
    searchLocal(query) {
      const q = query.trim().toLowerCase();
      if (!q) return [];
      return [...state.items.values()].filter((i) => JSON.stringify(i.data).toLowerCase().includes(q));
    },
    setLastContext: (context) => commit({ ...state, lastContext: context }),
    async syncNow() {},
    async retryFailed() {},
    async discardFailed() {},
    async queueUploads() {},
    async discardUpload() {},
  });

  return {
    getState: () => state,
    subscribe(listener) {
      listeners.add(listener);
      return () => {
        listeners.delete(listener);
      };
    },
    store() {
      cached ??= build();
      return cached;
    },
  };
}

let shared: MemoryNotes | null = null;

export function useMemoryStore(): NotesStore {
  const notes = useMemo(() => {
    shared ??= createMemoryNotes();
    return shared;
  }, []);
  return useSyncExternalStore(notes.subscribe, notes.store, notes.store);
}
