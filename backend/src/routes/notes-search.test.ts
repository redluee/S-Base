import { beforeEach, describe, expect, it } from "bun:test";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";
import { clearNotes, insertNote } from "./notes-test-helpers";

const entry = (text: string) => ({ text, attachments: [], home: null, topics: [], pinned: false, journal: false });

describe("notes search", () => {
  let cookie: string;
  let adminId: number;
  let testerId: number;

  beforeEach(async () => {
    ({ adminId, testerId } = await setupTestDb());
    clearNotes();
    cookie = await login();
  });

  async function search(q: string) {
    const res = await call(cookie, "GET", `/api/notes/search?q=${encodeURIComponent(q)}`);
    expect(res.status).toBe(200);
    return (await res.json()) as { item: { id: string }; snippet: string }[];
  }

  it("matches Dutch words without regard to diacritics and by prefix", async () => {
    const note = insertNote(adminId, "entry", entry("Een reünie met de café-eigenaar"));
    expect((await search("reunie")).map((h) => h.item.id)).toEqual([note.id]);
    expect((await search("CAFE eig")).map((h) => h.item.id)).toEqual([note.id]);
    expect((await search("reunie"))[0]?.snippet).toContain("<mark>");
  });

  it("excludes other users and deleted items but finds archived ones", async () => {
    insertNote(testerId, "entry", entry("geheim van tester"));
    insertNote(adminId, "entry", entry("geheim verwijderd"), { deletedAt: 5 });
    const archived = insertNote(adminId, "entry", entry("geheim gearchiveerd"), { archivedAt: 5 });
    expect((await search("geheim")).map((h) => h.item.id)).toEqual([archived.id]);
  });

  it("answers an empty list for garbage queries", async () => {
    insertNote(adminId, "entry", entry("iets"));
    for (const q of ['"', "***", "AND OR (", "'; DROP TABLE x;--", "   "]) expect(await search(q)).toEqual([]);
  });
});
