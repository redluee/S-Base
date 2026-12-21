import { beforeEach, describe, expect, it } from "bun:test";
import { existsSync } from "node:fs";
import { tmpdir } from "node:os";
import { UPLOADS_DIR } from "../db/paths";
import { notes } from "../context";
import { app } from "../index";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";
import type { NotesFileResult } from "../types/notes";
import { clearNotes } from "./notes-test-helpers";

function post(cookie: string, file: File) {
  const form = new FormData();
  form.append("file", file);
  return app.handle(
    new Request("http://localhost/api/notes/files", { method: "POST", headers: { Cookie: cookie }, body: form }),
  );
}

describe("notes files", () => {
  let cookie: string;
  let adminId: number;
  let testerId: number;

  beforeEach(async () => {
    ({ adminId, testerId } = await setupTestDb());
    clearNotes();
    cookie = await login();
  });

  it("writes uploads into the temporary test directory", async () => {
    expect(UPLOADS_DIR.startsWith(tmpdir())).toBe(true);
    const saved = (await (await post(cookie, new File(["tijdelijk"], "t.txt"))).json()) as NotesFileResult;
    expect(existsSync(`${UPLOADS_DIR}/${saved.url.replace("/api/uploads/", "")}`)).toBe(true);
  });

  it("stores a file once per hash", async () => {
    const first = (await (
      await post(cookie, new File(["hallo wereld"], "a.txt", { type: "text/plain" }))
    ).json()) as NotesFileResult;
    expect(first.existing).toBe(false);
    expect(first.hash).toMatch(/^[a-f0-9]{64}$/);
    expect(first.url).toMatch(/^\/api\/uploads\/notes_/);
    const second = (await (
      await post(cookie, new File(["hallo wereld"], "b.txt", { type: "text/plain" }))
    ).json()) as NotesFileResult;
    expect(second.existing).toBe(true);
    expect(second.url).toBe(first.url);
    const found = await call(cookie, "GET", `/api/notes/files/${first.hash}`);
    expect(((await found.json()) as NotesFileResult).url).toBe(first.url);
  });

  it("rejects unknown hashes and disallowed types", async () => {
    const missing = await call(cookie, "GET", `/api/notes/files/${"0".repeat(64)}`);
    expect(missing.status).toBe(404);
    expect(await missing.json()).toEqual({ error: "notes.fileNotFound" });
    expect((await post(cookie, new File(["x"], "evil.exe"))).status).toBe(400);
  });

  it("accepts video, audio and recording extensions", async () => {
    for (const name of ["a.webm", "b.ogg", "c.wav", "d.m4a", "e.mov", "f.mp4"]) {
      expect((await post(cookie, new File([name], name))).status).toBe(200);
    }
  });

  it("only lets the owner read the file", async () => {
    const saved = (await (await post(cookie, new File(["eigen"], "c.txt"))).json()) as NotesFileResult;
    const filename = (saved.url as string).replace("/api/uploads/", "");
    expect(notes.files.ownsFile(adminId, filename)).toBe(true);
    expect(notes.files.ownsFile(testerId, filename)).toBe(false);
    expect(notes.files.ownsFile(adminId, "notes_unknown.txt")).toBe(false);
  });
});
