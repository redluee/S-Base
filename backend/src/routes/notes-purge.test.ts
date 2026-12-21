import { beforeEach, describe, expect, it } from "bun:test";
import { existsSync } from "node:fs";
import { tmpdir } from "node:os";
import { notes } from "../context";
import db from "../db/client";
import { UPLOADS_DIR } from "../db/paths";
import { notesChanges, notesFiles } from "../db/schema/notes";
import { NOTES_SCHEMA_VERSION, type NotesChange } from "../shared/notes";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";
import type { NotesFileResult, NotesSyncResponse } from "../types/notes";
import { uploadFilenameOf, uploadPath } from "../utils/uploads";
import { clearNotes } from "./notes-test-helpers";

let admin: string;
let adminId: number;

function entry(id: string, urls: string[], baseRevision = 0): NotesChange {
  return {
    id,
    type: "entry",
    baseRevision,
    context: "work",
    subcategory: null,
    private: false,
    archivedAt: null,
    deletedAt: null,
    createdAt: 1000,
    data: {
      text: "x",
      attachments: urls.map((url) => ({ kind: "file", url })),
      home: null,
      topics: [],
      pinned: false,
      journal: false,
    },
  };
}

function page(id: string, body: string): NotesChange {
  return {
    id,
    type: "page",
    baseRevision: 0,
    context: "work",
    subcategory: null,
    private: false,
    archivedAt: null,
    deletedAt: null,
    createdAt: 1000,
    data: { title: "Pagina", body, projectId: null, topics: [] },
  };
}

async function sync(changes: NotesChange[], since = 0, deviceId = "laptop") {
  const res = await call(admin, "POST", "/api/notes/sync", {
    deviceId,
    schemaVersion: NOTES_SCHEMA_VERSION,
    since,
    changes,
  });
  return (await res.json()) as NotesSyncResponse;
}

function fileOnDisk(file: NotesFileResult): boolean {
  return existsSync(uploadPath(uploadFilenameOf(file.url) ?? "missing"));
}

function fileRows(): string[] {
  return db
    .select({ url: notesFiles.url })
    .from(notesFiles)
    .all()
    .map((r) => r.url);
}

beforeEach(async () => {
  ({ adminId } = await setupTestDb());
  clearNotes();
  db.delete(notesChanges).run();
  admin = await login();
});

describe("notes purge", () => {
  it("stores test uploads outside the repository", () => {
    expect(UPLOADS_DIR.startsWith(tmpdir())).toBe(true);
  });

  it("removes files only the purged item references", async () => {
    const own = await notes.files.upload(adminId, { file: new File(["alleen"], "a.txt") });
    const shared = await notes.files.upload(adminId, { file: new File(["gedeeld"], "b.txt") });
    const old = await notes.files.upload(adminId, { file: new File(["oud"], "c.txt") });
    const purgedId = crypto.randomUUID();
    const keptId = crypto.randomUUID();
    const first = await sync([entry(purgedId, [old.url]), entry(keptId, [shared.url])]);
    await sync([entry(purgedId, [own.url, shared.url, "/api/uploads/recipe_x.jpg"], 1)], first.seq);

    expect((await call(admin, "DELETE", `/api/notes/items/${purgedId}/purge`)).status).toBe(200);

    expect(fileOnDisk(own)).toBe(false);
    expect(fileOnDisk(old)).toBe(false);
    expect(fileOnDisk(shared)).toBe(true);
    expect(fileRows()).toEqual([shared.url]);
  });

  it("keeps files that another item's history still references", async () => {
    const file = await notes.files.upload(adminId, { file: new File(["historie"], "d.txt") });
    const purgedId = crypto.randomUUID();
    const keptId = crypto.randomUUID();
    const first = await sync([entry(purgedId, [file.url]), entry(keptId, [file.url])]);
    await sync([entry(keptId, [], 1)], first.seq);

    await call(admin, "DELETE", `/api/notes/items/${purgedId}/purge`);

    expect(fileOnDisk(file)).toBe(true);
    expect(fileRows()).toEqual([file.url]);
  });
});

describe("notes purge and files linked from text", () => {
  it("keeps a file another item links from its text", async () => {
    const file = await notes.files.upload(adminId, { file: new File(["tekst"], "e.txt") });
    const purgedId = crypto.randomUUID();
    await sync([entry(purgedId, [file.url]), page(crypto.randomUUID(), `Zie [bijlage](${file.url}) hier.`)]);

    await call(admin, "DELETE", `/api/notes/items/${purgedId}/purge`);

    expect(fileOnDisk(file)).toBe(true);
    expect(fileRows()).toEqual([file.url]);
  });

  it("removes files linked only from a purged page", async () => {
    const file = await notes.files.upload(adminId, { file: new File(["pagina"], "f.png") });
    const id = crypto.randomUUID();
    await sync([page(id, `![foto](${file.url})`)]);

    await call(admin, "DELETE", `/api/notes/items/${id}/purge`);

    expect(fileOnDisk(file)).toBe(false);
    expect(fileRows()).toEqual([]);
  });
});

describe("notes purge and stale devices", () => {
  it("does not recreate a purged item from an offline edit", async () => {
    const id = crypto.randomUUID();
    const created = await sync([entry(id, [])]);
    await call(admin, "DELETE", `/api/notes/items/${id}/purge`);
    const purgeSeen = await sync([], created.seq, "laptop");

    const stale = await sync([entry(id, [], 1)], created.seq, "phone");
    expect(stale.results).toEqual([{ id, status: "purged", revision: 0 }]);
    expect(stale.purged).toEqual([id]);
    expect((await call(admin, "GET", `/api/notes/items/${id}`)).status).toBe(404);

    const caughtUp = await sync([entry(id, [], 1)], purgeSeen.seq, "phone");
    expect(caughtUp.purged).toEqual([id]);
    expect((await call(admin, "GET", `/api/notes/items/${id}`)).status).toBe(404);
  });
});
