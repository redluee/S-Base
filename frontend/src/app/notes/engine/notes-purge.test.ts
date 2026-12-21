import { describe, expect, test } from "bun:test";
import { NOTES_SCHEMA_VERSION, type NotesItem } from "@backend/shared/notes";
import type { NotesSyncRequest } from "@backend/types/notes";
import { ApiError } from "@/lib/api/core";
import { createNotesEngine, type NotesEngineApi } from "./notes-engine";
import { NotesOfflineError } from "./notes-items";
import { memoryPersistence } from "./notes-storage";

function page(id: string, revision: number): NotesItem {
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
    deletedAt: 5,
    data: { title: "Weg", body: "", projectId: null, topics: [] },
  } as NotesItem;
}

function setup(purge: (id: string) => Promise<unknown>, online = true) {
  const syncs: NotesSyncRequest[] = [];
  const purged: string[] = [];
  const api: NotesEngineApi = {
    sync: async (body) => {
      syncs.push(structuredClone(body));
      return { seq: 1, schemaVersion: NOTES_SCHEMA_VERSION, items: [], results: [], more: false };
    },
    item: async (id) => page(id, 1),
    versions: async () => [],
    resolve: async (id) => page(id, 1),
    purge: async (id) => {
      purged.push(id);
      return purge(id);
    },
  };
  const engine = createNotesEngine({
    api,
    isOnline: () => online,
    persistence: memoryPersistence({ deviceId: "dev", seq: 1, items: [page("x", 1)], queue: [], lastContext: null }),
  });
  return { engine, syncs, purged };
}

describe("purge", () => {
  test("drops the item and its queued change after the server purged it", async () => {
    const { engine, syncs, purged } = setup(async () => ({ success: true }));
    await engine.load();
    const item = engine.getSnapshot().items.get("x");
    if (!item) throw new Error("missing");
    engine.restore(item);
    expect(engine.getQueue()).toHaveLength(1);
    await engine.purge(item);
    expect(purged).toEqual(["x"]);
    expect(engine.getSnapshot().items.has("x")).toBe(false);
    expect(engine.getQueue()).toHaveLength(0);
    await engine.sync();
    expect(syncs[0]?.changes).toEqual([]);
  });

  test("treats an item the server no longer has as purged", async () => {
    const { engine } = setup(async () => {
      throw new ApiError("notes.itemNotFound", 404);
    });
    await engine.load();
    const item = engine.getSnapshot().items.get("x");
    if (!item) throw new Error("missing");
    await engine.purge(item);
    expect(engine.getSnapshot().items.has("x")).toBe(false);
  });

  test("refuses offline without queueing or calling the server", async () => {
    const { engine, purged } = setup(async () => ({ success: true }), false);
    await engine.load();
    const item = engine.getSnapshot().items.get("x");
    if (!item) throw new Error("missing");
    await expect(engine.purge(item)).rejects.toBeInstanceOf(NotesOfflineError);
    expect(purged).toEqual([]);
    expect(engine.getSnapshot().items.has("x")).toBe(true);
    expect(engine.getQueue()).toHaveLength(0);
  });
});
