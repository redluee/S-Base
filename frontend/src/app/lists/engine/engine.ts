import { ApiError } from "@/lib/api/core";
import type { ListsApi } from "@/lib/api/lists";
import { createOfflineQueue, withKey } from "@/lib/offline-queue";
import { type OfflineStorage, removeKey } from "@/lib/offline-storage";
import { applyAll, applyOp } from "./apply";
import { EMPTY_DATA, type ListsData } from "./data";
import { classifyError, enqueueOp, type QueuedOp } from "./ops";
import { LISTS_CACHE_KEY, LISTS_QUEUE_KEY, loadData, saveData } from "./storage";

export type ListsTransport = Pick<ListsApi, "snapshot" | "put" | "remove" | "restore" | "check">;

export interface EngineEvents {
  onDropped?: (err: unknown) => void;
  onUnauthorized?: () => void;
}

export interface EngineDeps {
  api: ListsTransport;
  storage: OfflineStorage | null;
  isOnline: () => boolean;
  initial?: ListsData | null;
  events?: EngineEvents;
  /** Runs the sending of stored changes while no other tab does. */
  exclusive?: (work: () => Promise<void>) => Promise<void>;
  now?: () => string;
  refreshDelayMs?: number;
  retryDelayMs?: number;
}

export interface EngineState {
  data: ListsData;
  loaded: boolean;
  offline: boolean;
  pending: boolean;
}

const SAVE_DELAY_MS = 250;
const RETRY_DELAY_MS = 15_000;

function send(api: ListsTransport, op: QueuedOp): Promise<unknown> {
  if (op.kind === "put") return api.put(op.entity, op.id, op.body);
  if (op.kind === "delete") return api.remove(op.entity, op.id);
  if (op.kind === "restore") return api.restore(op.entity, op.id);
  return api.check(op.id, op.body);
}

export function createListsEngine(deps: EngineDeps) {
  const { api, storage } = deps;
  const now = deps.now ?? (() => new Date().toISOString());
  let handlers: EngineEvents = deps.events ?? {};
  const events = () => handlers;
  const stored = createOfflineQueue<QueuedOp>(storage, LISTS_QUEUE_KEY);
  let queue = stored.load().ops;
  const cached = deps.initial ?? loadData(storage);
  let data = applyAll(cached ?? EMPTY_DATA, queue, now());
  let loaded = cached !== null;
  let networkDown = false;
  let flushing: Promise<void> | null = null;
  let epoch = 0;
  let saveTimer: ReturnType<typeof setTimeout> | null = null;
  let refreshTimer: ReturnType<typeof setTimeout> | null = null;
  let retryTimer: ReturnType<typeof setTimeout> | null = null;
  let state: EngineState = compute();
  const listeners = new Set<() => void>();

  function compute(): EngineState {
    return { data, loaded, offline: !deps.isOnline() || networkDown, pending: queue.length > 0 };
  }
  function emit() {
    const next = compute();
    if (next.data === state.data && next.loaded === state.loaded && next.offline === state.offline && next.pending === state.pending) return;
    state = next;
    for (const listener of listeners) listener();
  }
  function persist() {
    if (saveTimer) clearTimeout(saveTimer);
    saveTimer = null;
    saveData(storage, data);
  }
  function persistSoon() {
    if (!saveTimer) saveTimer = setTimeout(persist, SAVE_DELAY_MS);
  }
  function setQueue(next: QueuedOp[]) {
    queue = next;
    stored.save(queue);
  }
  // The unsent changes stay on the device: they go out once this user is logged in again.
  function endSession() {
    if (saveTimer) clearTimeout(saveTimer);
    saveTimer = null;
    data = EMPTY_DATA;
    loaded = false;
    removeKey(storage, LISTS_CACHE_KEY);
    emit();
    events().onUnauthorized?.();
  }
  function scheduleRefresh() {
    if (refreshTimer) clearTimeout(refreshTimer);
    refreshTimer = setTimeout(() => {
      refreshTimer = null;
      if (deps.isOnline() && queue.length === 0) void refresh();
    }, deps.refreshDelayMs ?? 800);
  }

  function scheduleRetry() {
    if (retryTimer) clearTimeout(retryTimer);
    retryTimer = setTimeout(() => {
      retryTimer = null;
      void sync();
    }, deps.retryDelayMs ?? RETRY_DELAY_MS);
  }

  async function runFlush(): Promise<void> {
    let dropped = false;
    while (queue.length > 0) {
      if (stored.isSentElsewhere(queue[0])) {
        setQueue(queue.slice(1));
        continue;
      }
      try {
        await send(api, queue[0]);
      } catch (err) {
        const kind = classifyError(err);
        if (kind === "unauthorized") return endSession();
        if (kind === "transient") {
          networkDown = true;
          scheduleRetry();
          return emit();
        }
        dropped = true;
        events().onDropped?.(err);
      }
      networkDown = false;
      epoch += 1;
      setQueue(queue.slice(1));
      emit();
    }
    if (dropped) await refresh();
    else scheduleRefresh();
    if (queue.length > 0 && deps.isOnline() && !networkDown) return runFlush();
  }

  function flush(): Promise<void> {
    if (flushing) return flushing;
    if (!deps.isOnline() || queue.length === 0) return Promise.resolve();
    flushing = (deps.exclusive?.(runFlush) ?? runFlush()).finally(() => {
      flushing = null;
      emit();
    });
    return flushing;
  }

  function commit(ops: QueuedOp[]) {
    const frozen = flushing ? 1 : 0;
    for (const op of ops.map(withKey)) {
      data = applyOp(data, op, now());
      setQueue([...queue.slice(0, frozen), ...enqueueOp(queue.slice(frozen), op)]);
    }
    epoch += 1;
    persistSoon();
    emit();
    void flush();
  }

  async function refresh(): Promise<boolean> {
    if (!deps.isOnline()) return false;
    const started = epoch;
    try {
      const snapshot = await api.snapshot();
      networkDown = false;
      if (started !== epoch || queue.length > 0) {
        emit();
        if (queue.length === 0) scheduleRefresh();
        return false;
      }
      data = snapshot;
      loaded = true;
      persist();
      emit();
      return true;
    } catch (err) {
      const kind = classifyError(err);
      if (kind === "unauthorized") endSession();
      else if (kind === "transient") {
        networkDown = true;
        emit();
      }
      return false;
    }
  }

  async function sync(): Promise<void> {
    await flush();
    if (queue.length === 0) await refresh();
  }

  async function online<T>(work: () => Promise<T>): Promise<T> {
    await flush();
    if (!deps.isOnline() || queue.length > 0) throw new ApiError("lists.needsConnection", 503);
    try {
      return await work();
    } catch (err) {
      if (classifyError(err) === "unauthorized") endSession();
      throw err;
    }
  }

  function merge(update: (current: ListsData) => ListsData) {
    data = applyAll(update(data), queue, now());
    epoch += 1;
    persistSoon();
    emit();
  }

  return {
    getState: () => state,
    subscribe: (listener: () => void) => {
      listeners.add(listener);
      return () => void listeners.delete(listener);
    },
    commit,
    refresh,
    sync,
    online,
    merge,
    persist,
    setEvents: (next: EngineEvents) => {
      handlers = next;
    },
    refreshStatus: emit,
    dispose: () => {
      if (refreshTimer) clearTimeout(refreshTimer);
      if (retryTimer) clearTimeout(retryTimer);
      persist();
    },
  };
}

export type ListsEngine = ReturnType<typeof createListsEngine>;
