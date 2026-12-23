import { describe, expect, it } from "bun:test";
import { ApiError } from "@/lib/api/core";
import { createListsEngine, type ListsTransport } from "./engine";
import type { QueuedOp } from "./ops";
import { LISTS_QUEUE_KEY, loadData, loadQueue, memoryStorage } from "./storage";
import { makeData, makeItem, makeList } from "./test-data";

function fakeApi(fail: () => unknown = () => null) {
  const calls: string[] = [];
  const record = (label: string) => async () => {
    const err = fail();
    calls.push(label);
    if (err) throw err;
    return {} as never;
  };
  const api: ListsTransport = {
    snapshot: async () => makeData(),
    put: ((entity: string, id: string) => record(`put ${entity} ${id}`)()) as ListsTransport["put"],
    remove: ((entity: string, id: string) => record(`delete ${entity} ${id}`)()) as ListsTransport["remove"],
    restore: ((entity: string, id: string) => record(`restore ${entity} ${id}`)()) as ListsTransport["restore"],
    check: ((id: string) => record(`check ${id}`)()) as ListsTransport["check"],
  };
  return { api, calls };
}

const put = (id: string, body: object): QueuedOp => ({ entity: "items", id, kind: "put", body }) as QueuedOp;
const base = () => {
  const list = makeList();
  return { list, data: makeData({ lists: [list] }) };
};

describe("createListsEngine", () => {
  it("applies optimistically, replays in order and empties the queue", async () => {
    const { api, calls } = fakeApi();
    const { list, data } = base();
    const engine = createListsEngine({ api, storage: memoryStorage(), isOnline: () => true, initial: data, refreshDelayMs: 99999 });
    engine.commit([put("a", { listId: list.id, title: "Een" }), put("b", { listId: list.id, title: "Twee" })]);
    expect(engine.getState().data.items.map((i) => i.title)).toEqual(["Een", "Twee"]);
    await engine.sync();
    expect(calls.slice(0, 2)).toEqual(["put items a", "put items b"]);
    expect(engine.getState().pending).toBe(false);
    engine.dispose();
  });

  it("keeps the queue on a transient failure, persists it and flags offline", async () => {
    const { api } = fakeApi(() => new ApiError("x", 503));
    const storage = memoryStorage();
    const { list, data } = base();
    const engine = createListsEngine({ api, storage, isOnline: () => true, initial: data, refreshDelayMs: 99999 });
    engine.commit([put("a", { listId: list.id, title: "Een" })]);
    await engine.sync();
    expect(engine.getState()).toMatchObject({ pending: true, offline: true });
    expect(loadQueue(storage)).toHaveLength(1);
    engine.persist();
    expect(loadData(storage)?.items).toHaveLength(1);
    engine.dispose();
  });

  it("retries a transient failure by itself", async () => {
    let first = true;
    const { api } = fakeApi(() => {
      if (!first) return null;
      first = false;
      return new ApiError("x", 503);
    });
    const { list, data } = base();
    const engine = createListsEngine({
      api,
      storage: memoryStorage(),
      isOnline: () => true,
      initial: data,
      refreshDelayMs: 99999,
      retryDelayMs: 5,
    });
    engine.commit([put("a", { listId: list.id, title: "Een" })]);
    await new Promise((resolve) => setTimeout(resolve, 40));
    expect(engine.getState()).toMatchObject({ pending: false, offline: false });
    engine.dispose();
  });

  it("keeps queued edits when a server row is merged", () => {
    const { api } = fakeApi();
    const { list, data } = base();
    const item = makeItem(list.id, { title: "Server" });
    const engine = createListsEngine({
      api,
      storage: memoryStorage(),
      isOnline: () => false,
      initial: { ...data, items: [item] },
    });
    engine.commit([put(item.id, { title: "Lokaal" })]);
    engine.merge((current) => ({ ...current, items: [item] }));
    expect(engine.getState().data.items[0].title).toBe("Lokaal");
    engine.dispose();
  });

  it("drops a permanently failing op, reports it and refreshes", async () => {
    let first = true;
    const { api, calls } = fakeApi(() => {
      if (!first) return null;
      first = false;
      return new ApiError("lists.itemNotFound", 404);
    });
    const dropped: unknown[] = [];
    const { list, data } = base();
    const engine = createListsEngine({
      api,
      storage: memoryStorage(),
      isOnline: () => true,
      initial: data,
      events: { onDropped: (err) => dropped.push(err) },
      refreshDelayMs: 99999,
    });
    engine.commit([put("a", { listId: list.id, title: "Een" })]);
    engine.commit([put("b", { listId: list.id, title: "Twee" })]);
    await engine.sync();
    expect(dropped).toHaveLength(1);
    expect(calls).toEqual(["put items a", "put items b"]);
    expect(engine.getState().pending).toBe(false);
    engine.dispose();
  });

  it("clears everything on 401", async () => {
    const { api } = fakeApi(() => new ApiError("auth.required", 401));
    const storage = memoryStorage();
    const { list, data } = base();
    let unauthorized = 0;
    const engine = createListsEngine({
      api,
      storage,
      isOnline: () => true,
      initial: data,
      events: { onUnauthorized: () => (unauthorized += 1) },
      refreshDelayMs: 99999,
    });
    engine.commit([put("a", { listId: list.id, title: "Een" })]);
    await engine.sync();
    expect(unauthorized).toBe(1);
    expect(storage.get(LISTS_QUEUE_KEY)).toBeNull();
    expect(engine.getState().data.items).toHaveLength(0);
    engine.dispose();
  });

  it("overlays queued ops on a stale cache after a reload", () => {
    const { api } = fakeApi();
    const storage = memoryStorage();
    const { list, data } = base();
    const first = createListsEngine({ api, storage, isOnline: () => false, initial: data });
    first.commit([put("a", { listId: list.id, title: "Offline toegevoegd" })]);
    first.dispose();
    const second = createListsEngine({ api, storage, isOnline: () => false, initial: makeData({ lists: [list], items: [makeItem(list.id)] }) });
    expect(second.getState().data.items.map((i) => i.title)).toContain("Offline toegevoegd");
    expect(second.getState().pending).toBe(true);
  });

  it("refuses online-only work while ops are queued offline", async () => {
    const { api } = fakeApi();
    const engine = createListsEngine({ api, storage: memoryStorage(), isOnline: () => false });
    await expect(engine.online(async () => 1)).rejects.toMatchObject({ key: "lists.needsConnection" });
  });
});
