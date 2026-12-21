import { describe, expect, test } from "bun:test";
import type { NotesItem } from "@backend/shared/notes";
import { createNotesEngine, type NotesEngineApi } from "./notes-engine";
import { memoryPersistence, type PersistedNotes } from "./notes-storage";

const api: NotesEngineApi = {
  sync: async () => {
    throw new Error("offline");
  },
  item: async () => {
    throw new Error("unused");
  },
  versions: async () => [],
  resolve: async () => {
    throw new Error("unused");
  },
  purge: async () => ({ success: true }),
};

let counter = 0;
const uuid = () => `00000000-0000-4000-8000-${String(++counter).padStart(12, "0")}`;

const storedEntry = {
  id: "stored",
  type: "entry",
  createdAt: 1,
  updatedAt: 1,
  revision: 1,
  seq: 1,
  context: "work",
  subcategory: null,
  private: false,
  conflict: false,
  archivedAt: null,
  deletedAt: null,
  data: { text: "uit de cache", attachments: [], home: null, topics: [], pinned: false, journal: false },
} as NotesItem;

const entryInput = (text: string) => ({
  type: "entry" as const,
  data: { text, attachments: [], home: null, topics: [], pinned: false, journal: false },
});

describe("startup", () => {
  test("keeps captures made before the cache finished loading", async () => {
    const initial: PersistedNotes = { deviceId: "dev", seq: 1, items: [storedEntry], queue: [], lastContext: "work" };
    const persistence = memoryPersistence(initial);
    let release = () => {};
    const gate = new Promise<void>((resolve) => {
      release = resolve;
    });
    const slow = {
      load: async () => {
        await gate;
        return persistence.load();
      },
      save: persistence.save,
    };
    const engine = createNotesEngine({ api, persistence: slow, isOnline: () => false, uuid });
    const loading = engine.load();
    expect(engine.getSnapshot().ready).toBe(false);
    const early = engine.create(entryInput("snel getypt"));
    expect(engine.getSnapshot().items.has(early.id)).toBe(true);
    expect(persistence.current()?.items).toHaveLength(1);
    release();
    await loading;
    const snapshot = engine.getSnapshot();
    expect(snapshot.ready).toBe(true);
    expect([...snapshot.items.keys()].sort()).toEqual([early.id, "stored"].sort());
    expect(snapshot.pendingCount).toBe(1);
    expect(persistence.current()?.deviceId).toBe("dev");
    expect(persistence.current()?.items).toHaveLength(2);
  });

  test("a second load call reuses the first and sync waits for the cache", async () => {
    const initial: PersistedNotes = { deviceId: "dev", seq: 1, items: [storedEntry], queue: [], lastContext: "work" };
    const persistence = memoryPersistence(initial);
    let release = () => {};
    const gate = new Promise<void>((resolve) => {
      release = resolve;
    });
    let loads = 0;
    let syncCalls = 0;
    const slow = {
      load: async () => {
        loads += 1;
        await gate;
        return persistence.load();
      },
      save: persistence.save,
    };
    const counting: NotesEngineApi = {
      ...api,
      sync: async (body) => {
        syncCalls += 1;
        return api.sync(body);
      },
    };
    const engine = createNotesEngine({ api: counting, persistence: slow, isOnline: () => true, uuid });
    const first = engine.load();
    const early = engine.create(entryInput("snel getypt"));
    const second = engine.load();
    await engine.sync();
    expect(syncCalls).toBe(0);
    release();
    await Promise.all([first, second]);
    expect(loads).toBe(1);
    expect([...engine.getSnapshot().items.keys()].sort()).toEqual([early.id, "stored"].sort());
    expect(persistence.current()?.items).toHaveLength(2);
  });
});
