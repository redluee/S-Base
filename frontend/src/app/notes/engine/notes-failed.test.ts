import { describe, expect, test } from "bun:test";
import type { NotesItem, NotesItemOf, PageData } from "@backend/shared/notes";
import type { NotesChangeResult, NotesSyncRequest } from "@backend/types/notes";
import { ApiError } from "@/lib/api/core";
import { createNotesEngine, type NotesEngineApi } from "./notes-engine";
import { memoryPersistence } from "./notes-storage";

const page = (title: string): PageData => ({ title, body: "", projectId: null, topics: [] });

function serverItem(id: string, title: string, revision: number): NotesItem {
  return {
    id,
    type: "page",
    createdAt: 1,
    updatedAt: 1,
    revision,
    seq: revision,
    context: "work",
    subcategory: null,
    private: false,
    conflict: false,
    archivedAt: null,
    deletedAt: null,
    data: page(title),
  } as NotesItem;
}

let counter = 0;
const uuid = () => `00000000-0000-4000-9000-${String(++counter).padStart(12, "0")}`;

function setup(server: Map<string, NotesItem>, rejectTitle = "bad") {
  const calls: NotesSyncRequest[] = [];
  let offline = false;
  let seq = 10;
  const api: NotesEngineApi = {
    sync: async (body) => {
      if (offline) throw new TypeError("offline");
      calls.push(structuredClone(body));
      const results: NotesChangeResult[] = body.changes.map((c) => {
        const current = server.get(c.id);
        if ((c.data as { title?: string }).title === rejectTitle)
          return { id: c.id, status: "rejected", revision: current?.revision ?? 0, error: "notes.invalidItem" };
        const revision = (current?.revision ?? 0) + 1;
        server.set(c.id, serverItem(c.id, String(c.data.title), revision));
        return { id: c.id, status: "accepted", revision };
      });
      seq += 1;
      return { seq, schemaVersion: body.schemaVersion, items: body.since === 0 ? [...server.values()] : [], results, more: false };
    },
    item: async (id) => {
      if (offline) throw new TypeError("offline");
      const found = server.get(id);
      if (!found) throw new ApiError("notes.notFound", 404);
      return found;
    },
    versions: async () => [],
    resolve: async (id) => serverItem(id, "resolved", 9),
    purge: async () => ({ success: true }),
  };
  const persistence = memoryPersistence();
  const engine = createNotesEngine({ api, persistence, uuid, now: () => 100 });
  const pageA = () => engine.getSnapshot().items.get("a") as NotesItemOf<"page">;
  return { engine, calls, persistence, pageA, goOffline: () => (offline = true) };
}

async function rejectedEdit(title = "kept") {
  const server = new Map([["a", serverItem("a", "server", 3)]]);
  const ctx = setup(server);
  await ctx.engine.load();
  await ctx.engine.sync();
  ctx.engine.update(ctx.pageA(), { data: { title: "bad" } });
  const other = ctx.engine.create({ type: "page", data: page(title) });
  await ctx.engine.sync();
  return { ...ctx, server, other };
}

describe("failed changes", () => {
  test("discard reverts the item to the server state and leaves other changes alone", async () => {
    const { engine, server, other, persistence } = await rejectedEdit("queued");
    expect(engine.getSnapshot().failedCount).toBe(1);
    engine.update(other, { data: { title: "queued later" } });
    const queueBefore = structuredClone(engine.getQueue());
    await engine.discardFailed("a");
    expect(engine.getSnapshot().failedCount).toBe(0);
    expect(engine.getSnapshot().items.get("a")?.data).toMatchObject({ title: "server" });
    expect(engine.getQueue()).toEqual(queueBefore);
    expect(server.get(other.id)?.data).toMatchObject({ title: "queued" });
    expect(persistence.current()?.failed).toHaveLength(0);
  });

  test("discard of a rejected new item removes it locally", async () => {
    const ctx = setup(new Map());
    await ctx.engine.load();
    const made = ctx.engine.create({ type: "page", data: page("bad") });
    await ctx.engine.sync();
    await ctx.engine.discardFailed(made.id);
    expect(ctx.engine.getSnapshot().items.has(made.id)).toBe(false);
  });

  test("discard keeps a newer local edit that is still queued", async () => {
    const { engine, pageA } = await rejectedEdit();
    engine.update(pageA(), { data: { title: "fixed" } });
    await engine.discardFailed("a");
    expect(engine.getSnapshot().items.get("a")?.data).toMatchObject({ title: "fixed" });
    expect(engine.getQueue().filter((q) => q.change.id === "a")).toHaveLength(1);
  });

  test("discard while offline throws and keeps the failed change", async () => {
    const { engine, goOffline } = await rejectedEdit();
    goOffline();
    await expect(engine.discardFailed("a")).rejects.toThrow();
    expect(engine.getSnapshot().failedCount).toBe(1);
  });

  test("retry re-queues once with its original base so a newer server edit becomes a conflict", async () => {
    const { engine, server, calls } = await rejectedEdit();
    server.set("a", serverItem("a", "elsewhere", 5));
    calls.length = 0;
    await Promise.all([engine.retryFailed("a"), engine.retryFailed("a")]);
    await engine.sync();
    const sent = calls.flatMap((c) => c.changes).filter((c) => c.id === "a");
    expect(sent).toHaveLength(1);
    expect(sent[0].baseRevision).toBeLessThan(5);
    expect(engine.getSnapshot().failedCount).toBe(1);
  });

  test("retry does not duplicate a change that is already queued", async () => {
    const { engine, pageA, calls } = await rejectedEdit();
    engine.update(pageA(), { data: { title: "fixed" } });
    calls.length = 0;
    await engine.retryFailed("a");
    await engine.sync();
    expect(engine.getSnapshot().failedCount).toBe(0);
    const sent = calls.flatMap((c) => c.changes).filter((c) => c.id === "a");
    expect(sent).toHaveLength(1);
    expect(sent[0].data).toMatchObject({ title: "fixed" });
  });

  test("retry offline falls back to the known revision", async () => {
    const { engine, goOffline } = await rejectedEdit();
    goOffline();
    await engine.retryFailed("a");
    expect(engine.getSnapshot().failedCount).toBe(0);
    expect(engine.getQueue().find((q) => q.change.id === "a")?.change).toMatchObject({ baseRevision: 3, data: { title: "bad" } });
  });
});
