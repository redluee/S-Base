import { beforeEach, describe, expect, it } from "bun:test";
import { notes } from "../context";
import db from "../db/client";
import { notesChanges, notesItems } from "../db/schema/notes";
import { NOTES_SCHEMA_VERSION, type NotesChange } from "../shared/notes";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";
import type { NotesChangeResult, NotesItem, NotesSyncResponse, NotesVersion } from "../types/notes";

let admin: string;
let tester: string;
let adminId: number;

async function json<T>(res: Response | Promise<Response>): Promise<T> {
  return (await (await res).json()) as T;
}

function page(id: string, title: string, baseRevision = 0, extra: Partial<NotesChange> = {}): NotesChange {
  return {
    id,
    type: "page",
    baseRevision,
    context: "work",
    subcategory: null,
    private: false,
    archivedAt: null,
    deletedAt: null,
    createdAt: 1000,
    data: { title, body: "", projectId: null, topics: [] },
    ...extra,
  };
}

function sync(
  cookie: string,
  changes: NotesChange[],
  since = 0,
  deviceId = "device-a",
  schemaVersion = NOTES_SCHEMA_VERSION,
) {
  return call(cookie, "POST", "/api/notes/sync", { deviceId, schemaVersion, since, changes });
}

beforeEach(async () => {
  ({ adminId } = await setupTestDb());
  db.delete(notesItems).run();
  db.delete(notesChanges).run();
  admin = await login();
  tester = await login("tester");
});

describe("notes sync", () => {
  it("keeps both versions when two offline devices edit the same revision", async () => {
    const id = crypto.randomUUID();
    const created = await json<NotesSyncResponse>(sync(admin, [page(id, "Start")]));
    expect(created.results).toEqual([{ id, status: "accepted", revision: 1 }]);

    const first = await json<NotesSyncResponse>(sync(admin, [page(id, "Laptop", 1)], created.seq, "laptop"));
    expect(first.results[0]).toEqual({ id, status: "accepted", revision: 2 });

    const second = await json<NotesSyncResponse>(sync(admin, [page(id, "Phone", 1)], created.seq, "phone"));
    expect(second.results[0]).toEqual({ id, status: "conflict", revision: 3 });
    const item = second.items.find((i) => i.id === id);
    expect(item?.conflict).toBe(true);
    expect(item?.data).toMatchObject({ title: "Laptop" });

    const versions = await json<NotesVersion[]>(call(admin, "GET", `/api/notes/items/${id}/versions`));
    expect(versions.map((v) => v.revision)).toEqual([3, 2, 1]);
    expect(versions[0]).toMatchObject({ conflict: true, deviceId: "phone", baseRevision: 1 });
    expect(versions[0].item.data).toMatchObject({ title: "Phone" });
    expect(versions[1].item.data).toMatchObject({ title: "Laptop" });

    const resolved = await json<NotesItem>(
      call(admin, "POST", `/api/notes/items/${id}/resolve`, { revision: 3, deviceId: "phone" }),
    );
    expect(resolved).toMatchObject({ conflict: false, revision: 4, data: { title: "Phone" } });
    const fetched = await json<NotesItem>(call(admin, "GET", `/api/notes/items/${id}`));
    expect(fetched).toMatchObject({ conflict: false, revision: 4 });
  });

  it("validates data per type and drops unknown keys", async () => {
    const id = crypto.randomUUID();
    const rejected: NotesChangeResult = { id, status: "rejected", revision: 0, error: "notes.invalidItem" };
    const bad = page(id, "x", 0, { data: { title: 5, body: "", projectId: null, topics: [] } });
    expect((await json<NotesSyncResponse>(sync(admin, [bad]))).results).toEqual([rejected]);
    const missing = await json<NotesSyncResponse>(sync(admin, [page(id, "x", 0, { data: { title: "x" } })]));
    expect(missing.results).toEqual([rejected]);
    const badSub = await json<NotesSyncResponse>(sync(admin, [page(id, "x", 0, { subcategory: "minor" })]));
    expect(badSub.results).toEqual([rejected]);
    const long = await json<NotesSyncResponse>(sync(admin, [page(id, "x".repeat(301))]));
    expect(long.results).toEqual([rejected]);

    const ok = await json<NotesSyncResponse>(
      sync(admin, [page(id, "x", 0, { data: { title: "x", body: "", projectId: null, topics: [], extra: 1 } })]),
    );
    expect(ok.items[0].data).toEqual({ title: "x", body: "", projectId: null, topics: [] });
  });

  it("rejects a bad change without blocking the rest of the batch", async () => {
    const good = crypto.randomUUID();
    const bad = crypto.randomUUID();
    const later = crypto.randomUUID();
    const res = await sync(admin, [
      page(good, "goed"),
      page(bad, "x", 0, { data: { title: 5 } }),
      { ...page(later, "ander type"), type: "topic", data: { name: "t" } },
    ]);
    expect(res.status).toBe(200);
    const body = (await res.json()) as NotesSyncResponse;
    expect(body.results).toEqual([
      { id: good, status: "accepted", revision: 1 },
      { id: bad, status: "rejected", revision: 0, error: "notes.invalidItem" },
      { id: later, status: "accepted", revision: 1 },
    ]);
    const wrongType = await json<NotesSyncResponse>(
      sync(admin, [{ ...page(good, "x", 1), type: "topic", data: { name: "t" } }], body.seq),
    );
    expect(wrongType.results).toEqual([{ id: good, status: "rejected", revision: 1, error: "notes.invalidItem" }]);
    expect(body.items.map((i) => i.id)).toEqual([good, later]);
  });

  it("syncs deletion and archive marks as edits", async () => {
    const id = crypto.randomUUID();
    await sync(admin, [page(id, "x")]);
    const before = Date.now();
    const deleted = await json<NotesSyncResponse>(sync(admin, [page(id, "x", 1, { deletedAt: 5000 })], 1));
    expect(deleted.items[0]).toMatchObject({ id, revision: 2 });
    expect(deleted.items[0]?.deletedAt ?? 0).toBeGreaterThanOrEqual(before);
    const archived = await json<NotesSyncResponse>(
      sync(admin, [page(id, "x", 2, { deletedAt: null, archivedAt: 6000 })], deleted.seq),
    );
    expect(archived.items[0]).toMatchObject({ deletedAt: null, archivedAt: 6000, revision: 3 });
  });

  it("returns changes after since in seq order and pages", async () => {
    const ids = [crypto.randomUUID(), crypto.randomUUID(), crypto.randomUUID()];
    const all = await json<NotesSyncResponse>(
      sync(
        admin,
        ids.map((id) => page(id, id)),
      ),
    );
    expect(all.items.map((i) => i.id)).toEqual(ids);
    expect(all.more).toBe(false);
    const after = await json<NotesSyncResponse>(sync(admin, [], all.items[0].seq));
    expect(after.items.map((i) => i.id)).toEqual(ids.slice(1));
    expect(after.seq).toBe(all.seq);
    const none = await json<NotesSyncResponse>(sync(admin, [], all.seq));
    expect(none.items).toEqual([]);
    expect(none.seq).toBe(all.seq);
  });

  it("refuses writes from an outdated schema but allows reads", async () => {
    const outdated = await notes.sync.sync(adminId, { deviceId: "old", schemaVersion: 0, since: 0, changes: [] });
    expect(outdated.schemaVersion).toBe(NOTES_SCHEMA_VERSION);
    expect(
      notes.sync.sync(adminId, {
        deviceId: "old",
        schemaVersion: NOTES_SCHEMA_VERSION - 1,
        since: 0,
        changes: [page(crypto.randomUUID(), "x")],
      }),
    ).rejects.toThrow("notes.schemaOutdated");
  });

  it("hides items of other users", async () => {
    const id = crypto.randomUUID();
    await sync(admin, [page(id, "mine")]);
    const foreign = await json<NotesSyncResponse>(sync(tester, [page(id, "theirs", 1)]));
    expect(foreign.results).toEqual([{ id, status: "rejected", revision: 0, error: "notes.itemNotFound" }]);
    expect((await call(tester, "GET", `/api/notes/items/${id}`)).status).toBe(404);
    expect((await call(tester, "GET", `/api/notes/items/${id}/versions`)).status).toBe(404);
    expect((await call(tester, "DELETE", `/api/notes/items/${id}/purge`)).status).toBe(404);
    const theirs = await json<NotesSyncResponse>(sync(tester, []));
    expect(theirs.items).toEqual([]);
  });

  it("purges an item and tells other devices", async () => {
    const id = crypto.randomUUID();
    const created = await json<NotesSyncResponse>(sync(admin, [page(id, "x")]));
    expect((await call(admin, "DELETE", `/api/notes/items/${id}/purge`)).status).toBe(200);
    expect((await call(admin, "GET", `/api/notes/items/${id}`)).status).toBe(404);
    const after = await json<NotesSyncResponse>(sync(admin, [], created.seq, "other"));
    expect(after.purged).toEqual([id]);
    expect(after.seq).toBeGreaterThan(created.seq);
  });

  it("applies server changes over the current revision", async () => {
    const id = crypto.randomUUID();
    await sync(admin, [page(id, "x")]);
    const item = notes.sync.applyServerChange(adminId, page(id, "import", 0), "import");
    expect(item).toMatchObject({ revision: 2, conflict: false, data: { title: "import" } });
  });
});
