import { describe, expect, test } from "bun:test";
import type { TodoSnapshot, TodoTask } from "@backend/types/todo";
import { ApiError } from "@/lib/api/core";
import type { OfflineStorage } from "@/lib/offline-storage";
import { createTodoEngine } from "./todo-engine";
import { TODO_CACHE_KEY, TODO_QUEUE_KEY } from "./todo-offline-storage";
import type { TodoTransport } from "./todo-transport";

function task(id: number, position: number, title = `Taak ${id}`): TodoTask {
  return {
    id,
    title,
    categoryId: null,
    projectId: null,
    dueDate: null,
    flagged: false,
    notes: "",
    position,
    createdAt: "2025-12-01T00:00:00.000Z",
    lastEditedAt: "2025-12-01T00:00:00.000Z",
    completedAt: null,
    link: null,
    subtasks: [],
  };
}

function memoryStorage(): OfflineStorage & { data: Map<string, string> } {
  const data = new Map<string, string>();
  return {
    data,
    get: (key) => data.get(key) ?? null,
    set: (key, value) => void data.set(key, value),
    remove: (key) => void data.delete(key),
  };
}

function setup(snapshot: TodoSnapshot, online = true) {
  const state = {
    online,
    down: false,
    error: null as Error | null,
    calls: [] as string[],
    keys: [] as (string | undefined)[],
    loseCreateResponse: false,
    loseRemoveResponse: false,
    slowRemove: null as Promise<void> | null,
    slowSnapshot: null as Promise<void> | null,
    snapshot,
  };
  const guard = () => {
    if (state.error) throw state.error;
    if (state.down) throw new TypeError("Failed to fetch");
  };
  let nextId = 500;
  const api = {
    snapshot: async () => {
      guard();
      const answer = state.snapshot;
      if (state.slowSnapshot) await state.slowSnapshot;
      return answer;
    },
    tasks: {
      get: async (id: number) => task(id, 0),
      create: async (input: { title: string; clientKey?: string }) => {
        guard();
        state.calls.push(`create:${input.title}`);
        state.keys.push(input.clientKey);
        if (state.loseCreateResponse) {
          state.loseCreateResponse = false;
          throw new TypeError("Failed to fetch");
        }
        nextId += 1;
        return task(nextId, -5, input.title);
      },
      update: async (id: number, patch: object) => {
        guard();
        state.calls.push(`update:${id}:${JSON.stringify(patch)}`);
        return task(id, 0);
      },
      move: async (id: number) => task(id, 0),
      complete: async (id: number) => {
        guard();
        state.calls.push(`complete:${id}`);
        state.snapshot = { ...state.snapshot, tasks: state.snapshot.tasks.filter((t) => t.id !== id) };
        return { task: task(id, 0), completedCount: 99 };
      },
      uncomplete: async (id: number) => ({ task: task(id, 0), completedCount: 0 }),
      remove: async (id: number) => {
        guard();
        state.calls.push(`remove:${id}`);
        if (state.slowRemove) await state.slowRemove;
        if (state.loseRemoveResponse) {
          state.loseRemoveResponse = false;
          state.down = true;
          throw new TypeError("Failed to fetch");
        }
        return { success: true as const };
      },
      undelete: async (id: number) => {
        guard();
        state.calls.push(`undelete:${id}`);
        return task(id, 0);
      },
      restore: async (id: number) => task(id, 0),
    },
    subtasks: {},
    categories: {},
    projects: {},
  } as unknown as TodoTransport;
  const storage = memoryStorage();
  const remaps: [number, number][] = [];
  let synced = 0;
  const again = (initial?: TodoSnapshot) =>
    createTodoEngine({
      initial,
      api,
      storage,
      isOnline: () => state.online,
      events: () => ({ onRemap: (a, t) => void remaps.push([a, t.id]), onSynced: () => void (synced += 1) }),
      now: () => "2026-01-01T10:00:00.000Z",
      retryDelayMs: 5,
    });
  const engine = again();
  return { engine, again, state, storage, remaps, synced: () => synced };
}

const SNAPSHOT: TodoSnapshot = {
  tasks: [task(1, 0), task(2, 1)],
  categories: [],
  projects: [],
  completedCount: 5,
  recentCompleted: [],
};

describe("todo engine", () => {
  test("online snapshot refreshes the cache; offline snapshot serves it", async () => {
    const { engine, state, storage } = setup(SNAPSHOT);
    await engine.transport.snapshot();
    expect(storage.data.has(TODO_CACHE_KEY)).toBe(true);
    state.online = false;
    expect((await engine.transport.snapshot()).tasks.map((t) => t.id)).toEqual([1, 2]);
    expect(engine.getStatus().offline).toBe(false);
    engine.refreshStatus();
    expect(engine.getStatus().offline).toBe(true);
  });

  test("a new start shows offline moves once, in the order the user left them", async () => {
    const { engine, again, state } = setup({ ...SNAPSHOT, tasks: [task(1, 0), task(2, 1), task(3, 2)] });
    await engine.transport.snapshot();
    state.online = false;
    await engine.transport.tasks.move(1, { afterId: 2, beforeId: 3 });
    await engine.transport.tasks.move(2, { afterId: 3, beforeId: null });
    const order = async (from: typeof engine) =>
      [...(await from.transport.snapshot()).tasks].sort((a, b) => a.position - b.position).map((t) => t.id);
    expect(await order(engine)).toEqual([1, 3, 2]);
    expect(await order(again())).toEqual([1, 3, 2]);
  });

  test("offline complete queues, returns the cached count + 1, and replays on reconnect", async () => {
    const { engine, state, synced } = setup(SNAPSHOT);
    await engine.transport.snapshot();
    state.online = false;
    const result = await engine.transport.tasks.complete(1);
    expect(result.completedCount).toBe(6);
    expect(engine.getStatus().pending).toBe(true);
    expect((await engine.transport.snapshot()).tasks.map((t) => t.id)).toEqual([2]);
    state.online = true;
    await engine.sync();
    expect(state.calls).toEqual(["complete:1"]);
    expect(engine.getStatus().pending).toBe(false);
    expect(synced()).toBe(1);
  });

  test("offline create returns a temp id; later edits remap on replay", async () => {
    const { engine, state, remaps, storage } = setup(SNAPSHOT);
    await engine.transport.snapshot();
    state.online = false;
    const created = await engine.transport.tasks.create({ title: "Nieuw" });
    expect(created.id).toBeLessThan(0);
    await engine.transport.tasks.update(created.id, { flagged: true });
    await engine.transport.tasks.update(created.id, { notes: "n" });
    await engine.transport.tasks.complete(created.id);
    expect(JSON.parse(storage.data.get(TODO_QUEUE_KEY) ?? "{}").ops).toHaveLength(3);
    state.online = true;
    await engine.sync();
    expect(state.calls).toEqual(["create:Nieuw", 'update:501:{"flagged":true,"notes":"n"}', "complete:501"]);
    expect(remaps).toEqual([[created.id, 501]]);
    expect(storage.data.has(TODO_QUEUE_KEY)).toBe(false);
  });

  test("a transient failure while online queues the mutation instead of failing", async () => {
    const { engine, state } = setup(SNAPSHOT);
    await engine.transport.snapshot();
    state.down = true;
    const result = await engine.transport.tasks.remove(2);
    expect(result).toEqual({ success: true });
    expect(engine.getStatus().pending).toBe(true);
    expect(engine.getStatus().offline).toBe(true);
    state.down = false;
    await engine.sync();
    expect(state.calls).toEqual(["remove:2"]);
    expect(engine.getStatus()).toEqual({ offline: false, pending: false });
  });

  test("undoing a removal whose answer was lost brings the task back on the server too", async () => {
    const { engine, state } = setup(SNAPSHOT);
    await engine.transport.snapshot();
    state.loseRemoveResponse = true;
    await engine.transport.tasks.remove(2);
    await engine.sync();
    await engine.transport.tasks.undelete(2);
    state.down = false;
    await engine.sync();
    expect(state.calls.at(-1)).toBe("undelete:2");
  });

  test("a task that got its real id keeps answering to the temporary one", async () => {
    const { engine, state } = setup(SNAPSHOT);
    await engine.transport.snapshot();
    state.online = false;
    const created = await engine.transport.tasks.create({ title: "Nieuw" });
    state.online = true;
    await engine.sync();
    state.snapshot = { ...SNAPSHOT, tasks: [...SNAPSHOT.tasks, task(501, -5, "Nieuw")] };
    await engine.transport.snapshot();
    await engine.transport.tasks.update(created.id, { notes: "typed" });
    state.online = false;
    await engine.transport.tasks.complete(created.id);
    state.online = true;
    await engine.sync();
    expect(state.calls.slice(1)).toEqual(['update:501:{"notes":"typed"}', "complete:501"]);
  });

  test("a change survives closing the app before the server answered", async () => {
    const { engine, again, state } = setup(SNAPSHOT);
    await engine.transport.snapshot();
    state.slowRemove = new Promise(() => {});
    void engine.transport.tasks.remove(2);
    void engine.transport.tasks.undelete(2);
    engine.dispose();
    state.slowRemove = null;
    await again().sync();
    expect(state.calls).toEqual(["remove:2", "remove:2", "undelete:2"]);
  });

  test("the tasks of the page can be changed before the first refresh succeeded", async () => {
    const { again, state } = setup(SNAPSHOT);
    state.down = true;
    const engine = again(SNAPSHOT);
    expect((await engine.transport.tasks.complete(1)).completedCount).toBe(6);
    state.down = false;
    await engine.sync();
    expect(state.calls).toEqual(["complete:1"]);
  });

  test("unsent changes from an earlier visit are shown on top of the tasks of the page", async () => {
    const { engine, again, state } = setup(SNAPSHOT);
    await engine.transport.snapshot();
    state.online = false;
    await engine.transport.tasks.complete(1);
    state.online = true;
    state.down = true;
    const next = again({ ...SNAPSHOT, tasks: [...SNAPSHOT.tasks, task(3, 2)] });
    expect((await next.transport.snapshot()).tasks.map((t) => t.id)).toEqual([2, 3]);
  });

  test("changes to one task are sent one after the other, also when the first one fails", async () => {
    const { engine, state } = setup(SNAPSHOT);
    await engine.transport.snapshot();
    state.loseRemoveResponse = true;
    state.slowRemove = Bun.sleep(2);
    const removed = engine.transport.tasks.remove(2);
    const undone = engine.transport.tasks.undelete(2);
    await removed;
    state.down = false;
    await undone;
    await engine.sync();
    expect(state.calls.at(-1)).toBe("undelete:2");
  });

  test("a permanent error propagates and nothing is queued", async () => {
    const { engine, state, storage } = setup(SNAPSHOT);
    await engine.transport.snapshot();
    state.error = new ApiError("todo.taskNotFound", 404);
    await expect(engine.transport.tasks.complete(1)).rejects.toBeInstanceOf(ApiError);
    expect(storage.data.has(TODO_QUEUE_KEY)).toBe(false);
    expect(engine.getStatus().pending).toBe(false);
  });

  test("subtask and category mutations are rejected while offline", async () => {
    const { engine, state } = setup(SNAPSHOT, false);
    await expect(engine.transport.categories.create({ name: "x", color: "violet" })).rejects.toBeInstanceOf(ApiError);
    expect(state.calls).toEqual([]);
  });

  test("an older answer does not bring back a task that was completed meanwhile", async () => {
    const { engine, state } = setup(SNAPSHOT);
    let release = () => {};
    state.slowSnapshot = new Promise((resolve) => {
      release = resolve;
    });
    const loading = engine.transport.snapshot();
    await engine.transport.tasks.complete(1);
    release();
    expect((await loading).tasks.map((t) => t.id)).toEqual([2]);
    engine.dispose();
  });

  test("a create whose answer got lost is repeated with the same key", async () => {
    const { engine, state } = setup(SNAPSHOT);
    await engine.transport.snapshot();
    state.loseCreateResponse = true;
    await engine.transport.tasks.create({ title: "Melk" });
    await engine.sync();
    expect(state.calls).toEqual(["create:Melk", "create:Melk"]);
    expect(state.keys[0]).toBeString();
    expect(state.keys[1]).toBe(state.keys[0]);
    engine.dispose();
  });

  test("tries again by itself when the server was unreachable", async () => {
    const { engine, state } = setup(SNAPSHOT);
    await engine.transport.snapshot();
    state.down = true;
    await engine.transport.tasks.complete(1);
    expect(engine.getStatus()).toEqual({ offline: true, pending: true });
    state.down = false;
    await Bun.sleep(40);
    expect(state.calls).toEqual(["complete:1"]);
    expect(engine.getStatus()).toEqual({ offline: false, pending: false });
    engine.dispose();
  });

  test("a 401 clears the cache but keeps the unsent changes for the next login", async () => {
    const { engine, state, storage, again } = setup(SNAPSHOT);
    await engine.transport.snapshot();
    state.online = false;
    await engine.transport.tasks.complete(1);
    expect(storage.data.size).toBe(2);
    state.online = true;
    state.error = new ApiError("common.unauthorized", 401);
    await engine.sync();
    expect([...storage.data.keys()]).toEqual([TODO_QUEUE_KEY]);
    expect(state.calls).toEqual([]);

    state.error = null;
    const next = again();
    await next.sync();
    expect(state.calls).toEqual(["complete:1"]);
    expect(storage.data.has(TODO_QUEUE_KEY)).toBe(false);
  });

  test("two tabs keep each other's unsent changes", async () => {
    const { engine, state, storage, again } = setup(SNAPSHOT);
    await engine.transport.snapshot();
    state.online = false;
    const other = again();
    const created = await engine.transport.tasks.create({ title: "Links" });
    await engine.transport.tasks.update(created.id, { flagged: true });
    await other.transport.tasks.complete(2);

    const next = again();
    const shown = (await next.transport.snapshot()).tasks;
    expect(shown.map((t) => t.title)).toEqual(["Links", "Taak 1"]);
    expect(shown[0].flagged).toBe(true);
    state.online = true;
    await next.sync();
    expect(state.calls).toEqual(["create:Links", 'update:501:{"flagged":true}', "complete:2"]);
    expect(storage.data.has(TODO_QUEUE_KEY)).toBe(false);
  });

  test("the last change of the same task wins over an older one from another tab", async () => {
    const { engine, state, again } = setup(SNAPSHOT);
    await engine.transport.snapshot();
    state.online = false;
    const other = again();
    await other.transport.snapshot();
    await engine.transport.tasks.update(1, { title: "Eerst", flagged: true });
    await engine.transport.tasks.move(1, { afterId: 2, beforeId: null });
    await other.transport.tasks.update(1, { title: "Daarna" });
    await other.transport.tasks.move(1, { afterId: null, beforeId: 2 });

    const shown = (await again().transport.snapshot()).tasks;
    expect(shown.map((t) => [t.title, t.flagged])).toEqual([
      ["Daarna", true],
      ["Taak 2", false],
    ]);
  });

  test("a change taken over from another tab is sent once", async () => {
    const { engine, state, again } = setup(SNAPSHOT);
    await engine.transport.snapshot();
    state.online = false;
    await engine.transport.tasks.complete(1);
    const other = again();
    state.online = true;
    await engine.sync();
    await other.sync();
    expect(state.calls).toEqual(["complete:1"]);
    expect(other.getStatus().pending).toBe(false);
  });
});
