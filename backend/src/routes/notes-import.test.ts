import { beforeEach, describe, expect, it, spyOn } from "bun:test";
import { zipSync } from "fflate";
import { notes } from "../context";
import db from "../db/client";
import { notesImportSources, notesItems, todoCategories, todoProjects, todoSubtasks, todoTasks } from "../db/schema";
import type { NotesImportReport } from "../types/notes";
import { app } from "../index";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";
import { clearImports, editAsUser, itemIdOf, runGsd, sourceRows } from "./notes-import-test-helpers";

let cookie: string;
let adminId: number;
let taskId: number;

function todoSnapshot() {
  return JSON.stringify([
    db.select().from(todoCategories).all(),
    db.select().from(todoProjects).all(),
    db.select().from(todoTasks).all(),
    db.select().from(todoSubtasks).all(),
  ]);
}

beforeEach(async () => {
  ({ adminId } = await setupTestDb());
  clearImports();
  db.delete(todoTasks).run();
  db.delete(todoCategories).run();
  const category = db.insert(todoCategories).values({ userId: adminId, name: "Werk", color: "blue" }).returning().get();
  taskId = db
    .insert(todoTasks)
    .values({
      userId: adminId,
      title: "Rapport",
      categoryId: category.id,
      position: 1,
      createdAt: "2026-01-01T10:00:00.000Z",
      lastEditedAt: "2026-01-01T10:00:00.000Z",
    })
    .returning()
    .get().id;
  cookie = await login();
});

describe("notes import routes (dry run)", () => {
  it("answers a GSD dry run with proposals and never applies", async () => {
    const spy = spyOn(notes.sync, "applyServerChange");
    const res = await call(cookie, "POST", "/api/notes/import/gsd", { choices: [], dryRun: true });
    expect(res.status).toBe(200);
    const report = (await res.json()) as NotesImportReport;
    expect(report.dryRun).toBe(true);
    expect(report.counts.task).toBe(1);
    expect(report.counts.project).toBe(1);
    expect(report.mappings[0]?.targetLabel).toBe("project:work");
    expect(spy).not.toHaveBeenCalled();
    spy.mockRestore();
  });

  it("answers an Obsidian dry run for a zipped vault", async () => {
    const spy = spyOn(notes.sync, "applyServerChange");
    const enc = new TextEncoder();
    const zip = zipSync({
      "Vault/.obsidian/app.json": enc.encode("{}"),
      "Vault/Idee.md": enc.encode("Tekst met [[Idee]]\n- [ ] doe iets"),
    });
    const form = new FormData();
    form.append("file", new File([zip], "vault.zip", { type: "application/zip" }));
    form.append("dryRun", "true");
    const res = await app.handle(
      new Request("http://localhost/api/notes/import/obsidian", {
        method: "POST",
        headers: { Cookie: cookie },
        body: form,
      }),
    );
    expect(res.status).toBe(200);
    const report = (await res.json()) as NotesImportReport;
    expect(report.counts.page).toBe(1);
    expect(report.counts.task).toBe(1);
    expect(spy).not.toHaveBeenCalled();
    spy.mockRestore();
  });

  it("rejects a file that is not a zip", async () => {
    const form = new FormData();
    form.append("file", new File(["nope"], "vault.zip"));
    form.append("dryRun", "true");
    const res = await app.handle(
      new Request("http://localhost/api/notes/import/obsidian", {
        method: "POST",
        headers: { Cookie: cookie },
        body: form,
      }),
    );
    expect(res.status).toBe(400);
    expect(((await res.json()) as { error: string }).error).toBe("notes.importInvalidZip");
  });
});

describe("notes GSD import (real run)", () => {
  it("creates items, records sources and leaves GSD untouched", async () => {
    const before = todoSnapshot();
    const report = await runGsd(cookie);
    expect(report.dryRun).toBe(false);
    expect(report.created).toBe(2);
    expect(report.updated).toBe(0);
    expect(db.select().from(notesItems).all()).toHaveLength(2);
    const rows = sourceRows(adminId, "gsd");
    expect(rows).toHaveLength(2);
    expect(rows.every((row) => row.importedRevision === 1)).toBe(true);
    const task = notes.sync.get(adminId, itemIdOf(adminId, "gsd", `gsd:task:${taskId}`));
    expect(task.type === "task" && task.data.title).toBe("Rapport");
    expect(todoSnapshot()).toBe(before);
  });

  it("updates on a re-run without duplicating", async () => {
    await runGsd(cookie);
    const report = await runGsd(cookie);
    expect(report.created).toBe(0);
    expect(report.updated).toBe(2);
    expect(report.changedByUser).toEqual([]);
    expect(db.select().from(notesItems).all()).toHaveLength(2);
    expect(sourceRows(adminId, "gsd").every((row) => row.importedRevision === 2)).toBe(true);
  });

  it("keeps an item the user changed after the import", async () => {
    await runGsd(cookie);
    const id = itemIdOf(adminId, "gsd", `gsd:task:${taskId}`);
    const item = notes.sync.get(adminId, id);
    editAsUser(adminId, id, { data: { ...item.data, title: "Rapport herschreven" } } as Partial<typeof item>);
    const dry = await runGsd(cookie, true);
    expect(dry.changedByUser).toEqual([`gsd:task:${taskId}`]);
    const report = await runGsd(cookie);
    expect(report.changedByUser).toEqual([`gsd:task:${taskId}`]);
    expect(report.updated).toBe(1);
    const kept = notes.sync.get(adminId, id);
    expect(kept.type === "task" && kept.data.title).toBe("Rapport herschreven");
    expect(kept.conflict).toBe(false);
  });

  it("does not recreate items the user deleted or purged", async () => {
    await runGsd(cookie);
    const id = itemIdOf(adminId, "gsd", `gsd:task:${taskId}`);
    editAsUser(adminId, id, { deletedAt: 1_800_000_000_000 });
    const afterDelete = await runGsd(cookie);
    expect(afterDelete.removedByUser).toEqual([`gsd:task:${taskId}`]);
    expect(notes.sync.get(adminId, id).deletedAt).toBe(1_800_000_000_000);
    notes.sync.purge(adminId, id);
    const afterPurge = await runGsd(cookie);
    expect(afterPurge.removedByUser).toEqual([`gsd:task:${taskId}`]);
    expect(afterPurge.created).toBe(0);
    expect(db.select().from(notesItems).all()).toHaveLength(1);
  });

  it("treats rows from before the revision column by the last writer", async () => {
    await runGsd(cookie);
    db.update(notesImportSources).set({ importedRevision: null }).run();
    const id = itemIdOf(adminId, "gsd", `gsd:task:${taskId}`);
    const item = notes.sync.get(adminId, id);
    editAsUser(adminId, id, { data: { ...item.data, title: "Eigen titel" } } as Partial<typeof item>);
    const report = await runGsd(cookie);
    expect(report.changedByUser).toEqual([`gsd:task:${taskId}`]);
    expect(report.updated).toBe(1);
  });
});
