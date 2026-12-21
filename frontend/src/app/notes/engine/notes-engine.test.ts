import { describe, expect, test } from "bun:test";
import { NOTES_SCHEMA_VERSION, type NotesItem, type PageData } from "@backend/shared/notes";
import type { NotesSyncRequest, NotesSyncResponse } from "@backend/types/notes";
import { ApiError } from "@/lib/api/core";
import { createNotesEngine, type NotesEngineApi } from "./notes-engine";
import { backoffDelay, NotesOutdatedError } from "./notes-items";
import { resolveInheritance, searchItems } from "./notes-local";
import { enqueue, settle } from "./notes-queue";
import { memoryPersistence } from "./notes-storage";

const pageData = (title: string, projectId: string | null = null): PageData => ({
  title,
  body: "",
  projectId,
  topics: [],
});

function serverItem(id: string, title: string, revision: number, seq: number, extra: Partial<NotesItem> = {}): NotesItem {
  return {
    id,
    type: "page",
    createdAt: 1,
    updatedAt: 1,
    revision,
    seq,
    context: "work",
    subcategory: null,
    private: false,
    conflict: false,
    archivedAt: null,
    deletedAt: null,
    data: pageData(title),
    ...extra,
  } as NotesItem;
}

function fakeApi(handler: (body: NotesSyncRequest) => NotesSyncResponse | Promise<NotesSyncResponse>) {
  const calls: NotesSyncRequest[] = [];
  const api: NotesEngineApi = {
    sync: async (body) => {
      calls.push(structuredClone(body));
      return handler(body);
    },
    item: async (id) => serverItem(id, "server", 1, 1),
    versions: async () => [],
    resolve: async (id) => serverItem(id, "resolved", 9, 9),
    purge: async () => ({ success: true }),
  };
  return { api, calls };
}

let counter = 0;
const uuid = () => `00000000-0000-4000-8000-${String(++counter).padStart(12, "0")}`;

describe("queue", () => {
  test("coalesces edits per item and keeps the first base revision", () => {
    const first = serverItem("a", "one", 3, 3);
    let queue = enqueue([], first, 1);
    queue = enqueue(queue, { ...first, revision: 7, data: pageData("two") } as NotesItem, 2);
    expect(queue).toHaveLength(1);
    expect(queue[0].change.baseRevision).toBe(3);
    expect(queue[0].change.data).toMatchObject({ title: "two" });
  });

  test("settle drops sent entries and rebases ones edited in flight", () => {
    const a = serverItem("a", "a", 1, 1);
    const b = serverItem("b", "b", 1, 1);
    const sent = enqueue(enqueue([], a, 1), b, 2);
    const later = enqueue(sent, { ...b, data: pageData("b2") } as NotesItem, 3);
    const next = settle(later, sent, [
      { id: "a", status: "accepted", revision: 2 },
      { id: "b", status: "conflict", revision: 5 },
    ]);
    expect(next).toHaveLength(1);
    expect(next[0].change).toMatchObject({ id: "b", baseRevision: 5, data: { title: "b2" } });
  });

  test("settle keeps the original base revision when an edited change was rejected or purged", () => {
    const a = serverItem("a", "a", 3, 1);
    const b = serverItem("b", "b", 4, 1);
    const sent = enqueue(enqueue([], a, 1), b, 2);
    const later = enqueue(enqueue(sent, { ...a, data: pageData("a2") } as NotesItem, 3), {
      ...b,
      data: pageData("b2"),
    } as NotesItem, 4);
    const next = settle(later, sent, [
      { id: "a", status: "rejected", revision: 7, error: "notes.invalidItem" },
      { id: "b", status: "purged", revision: 0 },
    ]);
    expect(next.map((q) => q.change.baseRevision)).toEqual([3, 4]);
  });
});

describe("engine", () => {
  test("pushes queued changes with base revision and applies server state", async () => {
    const { api, calls } = fakeApi((body) => ({
      seq: 4,
      schemaVersion: NOTES_SCHEMA_VERSION,
      items: body.changes.map((c) => serverItem(c.id, String(c.data.title), 1, 4)),
      results: body.changes.map((c) => ({ id: c.id, status: "accepted" as const, revision: 1 })),
      more: false,
    }));
    const persistence = memoryPersistence();
    const engine = createNotesEngine({ api, persistence, uuid });
    await engine.load();
    const item = engine.create({ type: "page", data: pageData("Hallo"), context: "work" });
    engine.update(item, { data: { title: "Hallo daar" } });
    expect(engine.getSnapshot().pendingCount).toBe(1);
    await engine.sync();
    expect(calls[0].changes).toHaveLength(1);
    expect(calls[0].changes[0]).toMatchObject({ baseRevision: 0, data: { title: "Hallo daar" } });
    expect(calls[0].deviceId).toBe(engine.getDeviceId());
    const snapshot = engine.getSnapshot();
    expect(snapshot.pendingCount).toBe(0);
    expect(snapshot.syncState).toBe("idle");
    expect(snapshot.items.get(item.id)?.revision).toBe(1);
    expect(engine.getSeq()).toBe(4);
    expect(persistence.current()?.seq).toBe(4);
  });

  test("conflict result takes the server item with the conflict mark", async () => {
    const { api } = fakeApi((body) => ({
      seq: 8,
      schemaVersion: NOTES_SCHEMA_VERSION,
      items: [serverItem("x", "server", 3, 8, { conflict: true })],
      results: body.changes.map((c) => ({ id: c.id, status: "conflict" as const, revision: 3 })),
      more: false,
    }));
    const engine = createNotesEngine({
      api,
      persistence: memoryPersistence({
        deviceId: "dev",
        seq: 5,
        items: [serverItem("x", "start", 1, 5)],
        queue: [],
        lastContext: null,
      }),
    });
    await engine.load();
    const local = engine.getSnapshot().items.get("x");
    if (!local || local.type !== "page") throw new Error("missing");
    engine.update(local, { data: { title: "mine" } });
    await engine.sync();
    expect(engine.getSnapshot().items.get("x")).toMatchObject({ conflict: true, revision: 3 });
    expect(engine.getQueue()).toHaveLength(0);
  });

  test("outdated schema refuses writes but keeps reading", async () => {
    const { api } = fakeApi(() => {
      throw new ApiError("notes.schemaOutdated", 409);
    });
    const engine = createNotesEngine({ api, persistence: null, uuid });
    await engine.load();
    engine.create({ type: "page", data: pageData("x") });
    await engine.sync();
    expect(engine.getSnapshot().syncState).toBe("outdated");
    expect(() => engine.create({ type: "page", data: pageData("y") })).toThrow(NotesOutdatedError);
    expect(engine.searchLocal("x")).toHaveLength(1);
  });

  test("backs off after a failure and reports offline", async () => {
    let online = true;
    let time = 1000;
    const { api, calls } = fakeApi(() => {
      throw new TypeError("Failed to fetch");
    });
    const engine = createNotesEngine({ api, persistence: null, isOnline: () => online, now: () => time, uuid });
    await engine.load();
    await engine.sync();
    expect(engine.getSnapshot().syncState).toBe("error");
    await engine.sync(false);
    expect(calls).toHaveLength(1);
    time += backoffDelay(1);
    online = false;
    await engine.sync(false);
    expect(engine.getSnapshot().syncState).toBe("offline");
    expect(calls).toHaveLength(1);
  });

  test("keeps rejected changes in a failed list and lets later changes through", async () => {
    const { api, calls } = fakeApi((body) => ({
      seq: 6,
      schemaVersion: NOTES_SCHEMA_VERSION,
      items: body.changes.filter((c) => c.data.title !== "kapot").map((c) => serverItem(c.id, "ok", 1, 6)),
      results: body.changes.map((c) =>
        c.data.title === "kapot"
          ? { id: c.id, status: "rejected" as const, revision: 0, error: "notes.invalidItem" }
          : { id: c.id, status: "accepted" as const, revision: 1 },
      ),
      more: false,
    }));
    const persistence = memoryPersistence();
    const engine = createNotesEngine({ api, persistence, uuid, now: () => 50 });
    await engine.load();
    const bad = engine.create({ type: "page", data: pageData("kapot") });
    const good = engine.create({ type: "page", data: pageData("goed") });
    await engine.sync();
    const snapshot = engine.getSnapshot();
    expect(snapshot.syncState).toBe("idle");
    expect(snapshot.pendingCount).toBe(0);
    expect(snapshot.failedCount).toBe(1);
    expect(snapshot.failed[0]).toMatchObject({ error: "notes.invalidItem", failedAt: 50, change: { id: bad.id } });
    expect(snapshot.items.get(good.id)?.revision).toBe(1);
    expect(persistence.current()?.failed).toHaveLength(1);

    const later = engine.create({ type: "page", data: pageData("later") });
    await engine.sync();
    expect(calls.at(-1)?.changes.map((c) => c.id)).toEqual([later.id]);

    const reloaded = createNotesEngine({ api, persistence, uuid });
    await reloaded.load();
    expect(reloaded.getSnapshot().failedCount).toBe(1);
  });

  test("moves a change the server refuses as a whole batch to the failed list", async () => {
    const { api } = fakeApi((body) => {
      throw new ApiError("notes.invalidItem", 400, { id: body.changes[0].id });
    });
    const engine = createNotesEngine({ api, persistence: null, uuid });
    await engine.load();
    const bad = engine.create({ type: "page", data: pageData("x") });
    await engine.sync();
    expect(engine.getQueue()).toHaveLength(0);
    expect(engine.getSnapshot().failed.map((f) => f.change.id)).toEqual([bad.id]);
  });

  test("drops purged items", async () => {
    const { api } = fakeApi(() => ({
      seq: 9,
      schemaVersion: NOTES_SCHEMA_VERSION,
      items: [],
      results: [],
      more: false,
      purged: ["x"],
    }));
    const engine = createNotesEngine({
      api,
      persistence: memoryPersistence({
        deviceId: "dev",
        seq: 5,
        items: [serverItem("x", "start", 1, 5)],
        queue: [],
        lastContext: null,
      }),
    });
    await engine.load();
    await engine.sync();
    expect(engine.getSnapshot().items.has("x")).toBe(false);
  });
});

describe("local helpers", () => {
  test("searches title and body ignoring case and diacritics", () => {
    const items = [serverItem("a", "Café overleg", 1, 1), serverItem("b", "Anders", 1, 2)];
    expect(searchItems(items, "cafe").map((i) => i.id)).toEqual(["a"]);
    expect(searchItems(items, "  ")).toEqual([]);
    expect(searchItems([{ ...items[0], deletedAt: 5 } as NotesItem], "cafe")).toEqual([]);
  });

  test("inherits context and private flag from the project", () => {
    const project = { ...serverItem("p", "Project", 1, 1), type: "project", context: "zzp", subcategory: "it", private: true };
    const lookup = (id: string) => (id === "p" ? (project as NotesItem) : undefined);
    expect(resolveInheritance({ type: "task", data: { projectId: "p" } }, lookup, "work")).toEqual({
      context: "zzp",
      subcategory: "it",
      private: true,
    });
    expect(resolveInheritance({ type: "page", data: { projectId: null } }, lookup, "work")).toEqual({
      context: "work",
      subcategory: null,
      private: false,
    });
    expect(resolveInheritance({ type: "entry", data: { home: null, journal: true } }, lookup, null).private).toBe(true);
    expect(
      resolveInheritance({ type: "task", data: { projectId: "p" }, context: "college" }, lookup, null),
    ).toEqual({ context: "college", subcategory: null, private: true });
  });
});
