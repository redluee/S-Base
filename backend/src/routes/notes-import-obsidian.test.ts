import { beforeEach, describe, expect, it } from "bun:test";
import { existsSync } from "node:fs";
import { join } from "node:path";
import { zipSync } from "fflate";
import { notes } from "../context";
import db from "../db/client";
import { UPLOADS_DIR } from "../db/paths";
import { notesFiles, notesItems } from "../db/schema";
import { login } from "../test-http";
import { setupTestDb } from "../test-utils";
import { clearImports, itemIdOf, runObsidian, sourceRows } from "./notes-import-test-helpers";

const enc = new TextEncoder();
const pixel = new Uint8Array([137, 80, 78, 71, 13, 10, 26, 10, 1, 2, 3]);

function vault(): Uint8Array {
  return zipSync({
    "Kluis/.obsidian/app.json": enc.encode("{}"),
    "Kluis/Ideeen.md": enc.encode("---\ntags: [proef]\n---\nZie ![[schets.png]] en [[Plan]]\n- [ ] uitwerken"),
    "Kluis/Plan.md": enc.encode("---\ntype: project\n---\nDoel met [[handleiding.pdf]]"),
    "Kluis/2026-02-03.md": enc.encode("Vandaag ![](bijlagen/kopie.png)"),
    "Kluis/schets.png": pixel,
    "Kluis/bijlagen/kopie.png": pixel,
    "Kluis/handleiding.pdf": enc.encode("%PDF-1.4 proef"),
    "Kluis/los/ongebruikt.txt": enc.encode("niemand verwijst hiernaar"),
  });
}

let cookie: string;
let adminId: number;

beforeEach(async () => {
  ({ adminId } = await setupTestDb());
  clearImports();
  cookie = await login();
});

describe("notes Obsidian import (real run)", () => {
  it("creates items and records their sources", async () => {
    const report = await runObsidian(cookie, vault());
    expect(report.dryRun).toBe(false);
    expect(report.counts).toEqual({ topic: 1, entry: 1, page: 1, project: 1, task: 1 });
    expect(report.created).toBe(5);
    expect(db.select().from(notesItems).all()).toHaveLength(5);
    expect(sourceRows(adminId, "obsidian")).toHaveLength(5);
  });

  it("updates on a re-run without duplicating", async () => {
    await runObsidian(cookie, vault());
    const report = await runObsidian(cookie, vault());
    expect(report.created).toBe(0);
    expect(report.updated).toBe(5);
    expect(db.select().from(notesItems).all()).toHaveLength(5);
    expect(sourceRows(adminId, "obsidian")).toHaveLength(5);
  });

  it("stores referenced files once and attaches them", async () => {
    const report = await runObsidian(cookie, vault());
    expect(report.attachmentsStored).toBe(3);
    expect(report.unreferencedFiles).toEqual(["obsidian:file:los/ongebruikt.txt"]);
    const files = db.select().from(notesFiles).all();
    expect(files).toHaveLength(2);
    for (const file of files) expect(existsSync(join(UPLOADS_DIR, file.url.replace("/api/uploads/", "")))).toBe(true);
    const image = files.find((f) => f.name === "schets.png" || f.name === "kopie.png");
    if (!image) throw new Error("image not stored");
    const entry = notes.sync.get(adminId, itemIdOf(adminId, "obsidian", "obsidian:note:2026-02-03.md"));
    expect(entry.type === "entry" && entry.data.attachments.map((a) => a.url)).toEqual([image.url]);
    const page = notes.sync.get(adminId, itemIdOf(adminId, "obsidian", "obsidian:note:Ideeen.md"));
    expect(page.type === "page" && page.data.body).toContain(`![schets.png](${image.url})`);
    await runObsidian(cookie, vault());
    expect(db.select().from(notesFiles).all()).toHaveLength(2);
  });

  it("does not store files again for notes the user purged", async () => {
    const solo = zipSync({
      "2026-02-04.md": enc.encode("Foto ![](foto.png)"),
      "foto.png": new Uint8Array([137, 80, 78, 71, 13, 10, 26, 10, 9, 9]),
    });
    await runObsidian(cookie, solo);
    await notes.sync.purge(adminId, itemIdOf(adminId, "obsidian", "obsidian:note:2026-02-04.md"));
    expect(db.select().from(notesFiles).all()).toHaveLength(0);

    const report = await runObsidian(cookie, solo);
    expect(report.removedByUser).toEqual(["obsidian:note:2026-02-04.md"]);
    expect(report.attachmentsStored).toBe(0);
    expect(db.select().from(notesFiles).all()).toHaveLength(0);
  });

  it("only counts attachments in a dry run", async () => {
    const report = await runObsidian(cookie, vault(), true);
    expect(report.warnings).toContain("notes.import.attachmentsPending:3");
    expect(report.attachmentsStored).toBe(0);
    expect(db.select().from(notesFiles).all()).toHaveLength(0);
    expect(db.select().from(notesItems).all()).toHaveLength(0);
  });
});
