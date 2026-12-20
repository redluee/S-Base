import { unzipSync } from "fflate";
import { mkdtemp, readdir, rm } from "fs/promises";
import { tmpdir } from "os";
import { join } from "path";
import { beforeEach, describe, expect, it } from "bun:test";
import { notes } from "../context";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";
import { clearNotes, insertNote } from "./notes-test-helpers";

const entry = (text: string, urls: string[] = []) => ({
  text,
  attachments: urls.map((url) => ({ kind: "photo", url })),
  home: null,
  topics: ["idee"],
  pinned: false,
  journal: false,
});
const page = (title: string, body: string) => ({ title, body, projectId: null, topics: [] });

async function names(cookie: string, kind: string) {
  const res = await call(cookie, "GET", `/api/notes/export/${kind}`);
  expect(res.headers.get("content-type")).toBe("application/zip");
  return unzipSync(new Uint8Array(await res.arrayBuffer()));
}

describe("notes export", () => {
  let cookie: string;
  let adminId: number;

  beforeEach(async () => {
    ({ adminId } = await setupTestDb());
    clearNotes();
    cookie = await login();
    insertNote(adminId, "page", page("Openbaar plan", "Tekst"), { context: "work" });
    insertNote(adminId, "entry", entry("Prive gedachte", ["/api/uploads/notes_abc.jpg"]), {
      context: "private",
      private: true,
    });
    insertNote(adminId, "page", page("Oud", "x"), { context: "work", archivedAt: 1 });
    insertNote(adminId, "page", page("Weg", "x"), { context: "work", deletedAt: 1 });
    insertNote(adminId, "page", page("Los", "x"));
  });

  it("includes private items only in the full export", async () => {
    const full = Object.keys(await names(cookie, "full"));
    const safe = Object.keys(await names(cookie, "safe"));
    expect(full.some((p) => p.startsWith("private/entry/"))).toBe(true);
    expect(safe.some((p) => p.startsWith("private/"))).toBe(false);
    expect(safe).toContain("work/page/openbaar-plan.md");
    expect(safe).toContain("work/page/oud.md");
    expect(safe).toContain("geen-context/page/los.md");
    expect(safe.some((p) => p.includes("weg"))).toBe(false);
    expect(full).toContain("media.txt");
    expect(safe).not.toContain("media.txt");
  });

  it("writes frontmatter and a media list", async () => {
    const full = await names(cookie, "full");
    const md = new TextDecoder().decode(full["work/page/openbaar-plan.md"]);
    expect(md).toContain("type: page");
    expect(md).toContain("context: work");
    expect(md).toContain("# Openbaar plan");
    expect(new TextDecoder().decode(full["media.txt"])).toContain("/api/uploads/notes_abc.jpg");
  });

  it("writes the nightly folder trees", async () => {
    const dir = await mkdtemp(join(tmpdir(), "notes-export-"));
    try {
      await notes.exports.writeNightly(dir);
      await notes.exports.writeNightly(dir);
      const root = join(dir, "notes-export", String(adminId));
      expect((await readdir(root)).sort()).toEqual(["full", "safe"]);
      expect(await Bun.file(join(root, "full", "private/entry/prive-gedachte.md")).exists()).toBe(true);
      expect(await Bun.file(join(root, "safe", "private/entry/prive-gedachte.md")).exists()).toBe(false);
    } finally {
      await rm(dir, { recursive: true, force: true });
    }
  });
});
