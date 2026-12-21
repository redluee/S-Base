import { afterEach, beforeEach, describe, expect, it, setSystemTime } from "bun:test";
import { existsSync } from "node:fs";
import { eq } from "drizzle-orm";
import { notes } from "../context";
import db from "../db/client";
import { notesChanges, notesFiles, notesVersions } from "../db/schema/notes";
import { NOTES_SCHEMA_VERSION, type NotesChange, TRASH_DAYS } from "../shared/notes";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";
import type { NotesSyncResponse } from "../types/notes";
import { uploadFilenameOf, uploadPath } from "../utils/uploads";
import { clearNotes } from "./notes-test-helpers";

const DAY = 86_400_000;
const HOUR = 3_600_000;

let admin: string;
let adminId: number;
let clock = Date.now() + 365 * DAY;

function entry(id: string, deletedAt: number, url: string): NotesChange {
  return {
    id,
    type: "entry",
    baseRevision: 0,
    context: "work",
    subcategory: null,
    private: false,
    archivedAt: null,
    deletedAt,
    createdAt: deletedAt - DAY,
    data: { text: "x", attachments: [{ kind: "file", url }], home: null, topics: [], pinned: false, journal: false },
  };
}

async function sync(changes: NotesChange[], since = 0) {
  const res = await call(admin, "POST", "/api/notes/sync", {
    deviceId: "laptop",
    schemaVersion: NOTES_SCHEMA_VERSION,
    since,
    changes,
  });
  return (await res.json()) as NotesSyncResponse;
}

function versionCount(id: string): number {
  return db.select().from(notesVersions).where(eq(notesVersions.itemId, id)).all().length;
}

beforeEach(async () => {
  ({ adminId } = await setupTestDb());
  clearNotes();
  db.delete(notesChanges).run();
  admin = await login();
  clock += 2 * HOUR;
  setSystemTime(new Date(clock));
});

afterEach(() => {
  setSystemTime();
});

describe("notes automatic purge", () => {
  it("purges items in the trash longer than the trash period on the next sync", async () => {
    const oldFile = await notes.files.upload(adminId, { file: new File(["oud"], "oud.txt") });
    const recentFile = await notes.files.upload(adminId, { file: new File(["recent"], "recent.txt") });
    const oldId = crypto.randomUUID();
    const recentId = crypto.randomUUID();
    const created = await sync([
      entry(oldId, clock - (TRASH_DAYS + 1) * DAY, oldFile.url),
      entry(recentId, clock - (TRASH_DAYS - 1) * DAY, recentFile.url),
    ]);
    expect(versionCount(oldId)).toBe(1);

    clock += 2 * HOUR;
    setSystemTime(new Date(clock));
    const pulled = await sync([], created.seq);

    expect(pulled.purged).toEqual([oldId]);
    expect((await call(admin, "GET", `/api/notes/items/${oldId}`)).status).toBe(404);
    expect(versionCount(oldId)).toBe(0);
    expect(existsSync(uploadPath(uploadFilenameOf(oldFile.url) ?? "missing"))).toBe(false);
    expect((await call(admin, "GET", `/api/notes/items/${recentId}`)).status).toBe(200);
    expect(versionCount(recentId)).toBe(1);
    expect(db.select({ url: notesFiles.url }).from(notesFiles).all()).toEqual([{ url: recentFile.url }]);
  });

  it("checks the trash at most once an hour per user", async () => {
    const file = await notes.files.upload(adminId, { file: new File(["a"], "a.txt") });
    const id = crypto.randomUUID();
    const created = await sync([entry(id, clock - (TRASH_DAYS + 1) * DAY, file.url)]);

    clock += 10 * 60_000;
    setSystemTime(new Date(clock));
    const soon = await sync([], created.seq);

    expect(soon.purged).toEqual([]);
    expect((await call(admin, "GET", `/api/notes/items/${id}`)).status).toBe(200);
  });
});
