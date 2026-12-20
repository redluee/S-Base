import { beforeEach, describe, expect, it, spyOn } from "bun:test";
import { zipSync } from "fflate";
import { notes } from "../context";
import db from "../db/client";
import { todoCategories, todoTasks } from "../db/schema";
import type { NotesImportReport } from "../types/notes";
import { app } from "../index";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";

let cookie: string;

beforeEach(async () => {
  const { adminId } = await setupTestDb();
  db.delete(todoTasks).run();
  db.delete(todoCategories).run();
  const category = db.insert(todoCategories).values({ userId: adminId, name: "Werk", color: "blue" }).returning().get();
  db.insert(todoTasks)
    .values({
      userId: adminId,
      title: "Rapport",
      categoryId: category.id,
      position: 1,
      createdAt: "2026-01-01T10:00:00.000Z",
      lastEditedAt: "2026-01-01T10:00:00.000Z",
    })
    .run();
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
