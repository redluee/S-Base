import type { TodoCompletionResult, TodoSnapshot, TodoTask } from "@backend/types/todo";
import { ApiError } from "@/lib/api/core";
import { newId } from "@/lib/ids";
import { createTurns } from "@/lib/in-turn";
import { createOfflineQueue, withKey } from "@/lib/offline-queue";
import { type OfflineStorage, removeKey } from "@/lib/offline-storage";
import {
  applyOp,
  applyQueue,
  applyStoredQueue,
  classifyTodoError,
  completionResult,
  createTempTaskId,
  EMPTY_SNAPSHOT,
  enqueueOp,
  isTempTaskId,
  opTargetId,
  opTaskIds,
  type OfflineView,
  type QueuedOp,
  type QueueState,
  remapView,
  renameOp,
  replayQueue,
  sendOp,
  tasksOf,
} from "./offline-todo";
import { loadView, saveView, TODO_CACHE_KEY, TODO_QUEUE_KEY } from "./todo-offline-storage";
import { onlineOnlyTransport } from "./todo-engine-online";
import { upsertTask } from "./todo-state";
import type { TodoTransport, TodoTransportEvents } from "./todo-transport";

export interface TodoEngineDeps {
  api: TodoTransport;
  storage: OfflineStorage | null;
  isOnline: () => boolean;
  events: () => TodoTransportEvents;
  /** The tasks that the page was made with. */
  initial?: TodoSnapshot | null;
  /** Runs the sending of stored changes while no other tab does. */
  exclusive?: (work: () => Promise<void>) => Promise<void>;
  now?: () => string;
  retryDelayMs?: number;
}

export interface TodoEngineStatus {
  offline: boolean;
  pending: boolean;
}

type Result<T> = (v: OfflineView, id: number) => T | null;
type WriteThrough<T> = (v: OfflineView, value: T, op: QueuedOp) => OfflineView;

const withRealIds = ({ ops, idMap }: QueueState): QueueState => ({ ops: ops.map((op) => renameOp(op, idMap)), idMap });

const REFRESH_DELAY_MS = 800;
const RETRY_DELAY_MS = 15_000;

export function createTodoEngine(deps: TodoEngineDeps) {
  const { api, storage } = deps;
  const now = deps.now ?? (() => new Date().toISOString());
  const stored = createOfflineQueue<QueuedOp>(storage, TODO_QUEUE_KEY);
  let queue = withRealIds(stored.load());
  let view = firstView();
  let frozen = 0;
  let flushing: Promise<void> | null = null;
  let networkDown = false;
  let refreshTimer: ReturnType<typeof setTimeout> | null = null;
  let retryTimer: ReturnType<typeof setTimeout> | null = null;
  let changes = 0;
  const running = new Set<Promise<unknown>>();
  // On their way to the server. They are stored as well: the app may be closed before the answer is there.
  let unanswered: QueuedOp[] = [];
  const inTurn = createTurns();
  let status: TodoEngineStatus = { offline: false, pending: queue.ops.length > 0 };
  const listeners = new Set<() => void>();

  function firstView(): OfflineView | null {
    const cached = loadView(storage);
    if (deps.initial && deps.isOnline()) {
      return applyQueue({ snapshot: deps.initial, trash: cached ? tasksOf(cached) : [] }, queue.ops, now());
    }
    return cached && applyStoredQueue(cached, cached.changes, queue.ops, now());
  }

  const computeStatus = (): TodoEngineStatus => ({
    offline: !deps.isOnline() || networkDown,
    pending: queue.ops.length > 0,
  });
  const emit = () => {
    const next = computeStatus();
    if (next.offline === status.offline && next.pending === status.pending) return;
    status = next;
    for (const listener of listeners) listener();
  };
  const setNetworkDown = (down: boolean) => {
    networkDown = down;
    if (retryTimer) clearTimeout(retryTimer);
    retryTimer = down
      ? setTimeout(() => {
          retryTimer = null;
          void sync();
        }, deps.retryDelayMs ?? RETRY_DELAY_MS)
      : null;
    emit();
  };
  const store = () => stored.save([...queue.ops, ...unanswered], queue.idMap);
  const setQueue = (next: QueueState) => {
    queue = next;
    store();
    emit();
  };
  const setView = (next: OfflineView) => {
    view = next;
    saveView(storage, view, queue.ops);
  };
  // The unsent changes stay on the device: they go out once this user is logged in again.
  const endSession = () => {
    view = null;
    frozen = 0;
    removeKey(storage, TODO_CACHE_KEY);
    emit();
  };
  const unavailable = () => new ApiError("todo.saveFailed", 503);

  async function track<T>(work: () => Promise<T>): Promise<T> {
    changes += 1;
    const request = work();
    running.add(request);
    try {
      return await request;
    } finally {
      running.delete(request);
      changes += 1;
    }
  }

  // An answer that was on its way while something changed may still hold the old state, and
  // would bring back a task that was just completed. Then it asks again.
  async function fetchSnapshot(): Promise<TodoSnapshot> {
    for (;;) {
      await Promise.allSettled(running);
      if (queue.ops.length > 0 && view) return view.snapshot;
      const before = changes;
      const snapshot = await api.snapshot();
      setNetworkDown(false);
      if (before !== changes) continue;
      setView({ snapshot, trash: view?.trash ?? [] });
      return snapshot;
    }
  }

  function failure(err: unknown): "transient" | "permanent" {
    const kind = classifyTodoError(err);
    if (kind === "unauthorized") {
      endSession();
      return "permanent";
    }
    if (kind === "transient") setNetworkDown(true);
    return kind;
  }

  async function runFlush(notify: boolean): Promise<void> {
    let flushed = false;
    do {
      const before = queue.ops.length;
      frozen = before;
      const result = await replayQueue(queue, api.tasks, {
        isDone: (op) => op.kind !== "create" && stored.isSentElsewhere(op),
        onRemap: (tempId, task) => {
          if (view) setView(remapView(view, tempId, task));
          deps.events().onRemap(tempId, task);
        },
        onProgress: (progress) => {
          changes += 1;
          frozen = Math.max(0, frozen - 1);
          setQueue({ idMap: progress.idMap, ops: queue.ops.slice(1) });
        },
      });
      frozen = 0;
      flushed = flushed || before > 0;
      if (result.stoppedBy === "unauthorized") return endSession();
      if (result.stoppedBy === "transient") return setNetworkDown(true);
    } while (queue.ops.length > 0);
    setNetworkDown(false);
    if (flushed && notify) deps.events().onSynced();
  }

  function flush(notify = true): Promise<void> {
    if (flushing) return flushing;
    if (!deps.isOnline() || queue.ops.length === 0) return Promise.resolve();
    const send = () => runFlush(notify);
    flushing = (deps.exclusive?.(send) ?? send()).finally(() => {
      flushing = null;
    });
    return flushing;
  }

  async function sync(): Promise<void> {
    await flush();
    if (queue.ops.length > 0) await flush();
    if (deps.isOnline() && (queue.ops.length === 0 || view)) {
      try {
        deps.events().onSnapshot?.(await fetchSnapshot());
      } catch (err) {
        failure(err);
      }
    }
  }

  function scheduleRefresh() {
    if (refreshTimer) clearTimeout(refreshTimer);
    refreshTimer = setTimeout(() => {
      refreshTimer = null;
      if (deps.isOnline() && queue.ops.length === 0) void fetchSnapshot().catch(failure);
    }, REFRESH_DELAY_MS);
  }

  function enqueue(op: QueuedOp) {
    const tail = enqueueOp(queue.ops.slice(frozen), withKey(op));
    setQueue({ ...queue, ops: [...queue.ops.slice(0, frozen), ...tail] });
  }

  function queueOp<T>(op: QueuedOp, result: (v: OfflineView) => T | null): T {
    const base = view ?? applyQueue({ snapshot: EMPTY_SNAPSHOT, trash: [] }, queue.ops, now());
    const applied = applyOp(base, op, now());
    const value = result(applied);
    if (value === null) throw unavailable();
    enqueue(op);
    setView(applied);
    changes += 1;
    void flush();
    return value;
  }

  function mutate<T>(asked: QueuedOp, result: Result<T>, writeThrough: WriteThrough<T>): Promise<T> {
    const change = withKey(asked);
    unanswered = [...unanswered, change];
    store();
    const settle = () => {
      unanswered = unanswered.filter((other) => other !== change);
      store();
    };
    return track(() => inTurn(opTaskIds(asked), () => perform(renameOp(change, queue.idMap), result, writeThrough).finally(settle)));
  }

  async function perform<T>(op: QueuedOp, result: Result<T>, writeThrough: WriteThrough<T>): Promise<T> {
    const later = () => queueOp(op, (v) => result(v, opTargetId(op)));
    if (queue.ops.length > 0 || !deps.isOnline() || opTaskIds(op).some(isTempTaskId)) return later();
    try {
      const value = (await sendOp(api.tasks, op)) as T;
      setNetworkDown(false);
      if (view) setView(writeThrough(view, value, op));
      return value;
    } catch (err) {
      if (failure(err) === "permanent") throw err;
      return later();
    }
  }

  async function onlineOnly<T>(ids: number[], send: () => Promise<T>): Promise<T> {
    if (!deps.isOnline() || ids.some(isTempTaskId)) throw unavailable();
    try {
      const value = await track(send);
      setNetworkDown(false);
      scheduleRefresh();
      return value;
    } catch (err) {
      failure(err);
      throw err;
    }
  }

  const upserting = (v: OfflineView, task: TodoTask): OfflineView => ({
    snapshot: { ...v.snapshot, tasks: upsertTask(v.snapshot.tasks, task) },
    trash: v.trash.filter((t) => t.id !== task.id),
  });
  const openTask = (v: OfflineView, id: number) => v.snapshot.tasks.find((t) => t.id === id) ?? null;
  const isRemoved = (v: OfflineView, id: number) =>
    v.trash.some((t) => t.id === id) ? { success: true as const } : null;
  const applying = (v: OfflineView, _: unknown, op: QueuedOp) => applyOp(v, op, now());
  const counting = (v: OfflineView, { completedCount }: TodoCompletionResult, op: QueuedOp): OfflineView => {
    const applied = applyOp(v, op, now());
    return { ...applied, snapshot: { ...applied.snapshot, completedCount } };
  };
  const realId = (id: number) => queue.idMap[String(id)] ?? id;

  const tasks: TodoTransport["tasks"] = {
    get: (id) => onlineOnly([realId(id)], () => api.tasks.get(realId(id))),
    restore: (id) => onlineOnly([realId(id)], () => api.tasks.restore(realId(id))),
    create: (values) => {
      const input = { ...values, clientKey: values.clientKey ?? newId() };
      return mutate({ kind: "create", tempId: createTempTaskId(), input }, openTask, upserting);
    },
    update: (id, patch) => mutate({ kind: "update", id, patch }, openTask, upserting),
    move: (id, move) => mutate({ kind: "move", id, move }, openTask, upserting),
    complete: (id) => mutate({ kind: "complete", id }, completionResult, counting),
    uncomplete: (id) => mutate({ kind: "uncomplete", id }, completionResult, counting),
    remove: (id) => mutate({ kind: "remove", id }, isRemoved, applying),
    undelete: (id) => mutate({ kind: "undelete", id }, openTask, upserting),
  };

  const transport: TodoTransport = {
    snapshot: async () => {
      if (deps.isOnline() && queue.ops.length > 0) await flush(false);
      if (deps.isOnline() && queue.ops.length === 0) {
        try {
          return await fetchSnapshot();
        } catch (err) {
          if (failure(err) === "permanent") throw err;
        }
      }
      if (view) return view.snapshot;
      throw unavailable();
    },
    tasks,
    ...onlineOnlyTransport(api, onlineOnly, realId),
  };

  return {
    transport,
    sync,
    refreshStatus: emit,
    getStatus: () => status,
    subscribe: (listener: () => void) => {
      listeners.add(listener);
      return () => {
        listeners.delete(listener);
      };
    },
    dispose: () => {
      if (refreshTimer) clearTimeout(refreshTimer);
      if (retryTimer) clearTimeout(retryTimer);
    },
  };
}
