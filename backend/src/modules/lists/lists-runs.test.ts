import { beforeEach, describe, expect, it } from "bun:test";
import { ListsService } from ".";
import { expectError, newId, resetLists, seedItem, seedList } from "./lists-test-helpers";

const service = new ListsService();
let adminId: number;
let testerId: number;
let listId: string;
let itemId: string;
let dailyItemId: string;
let dailyGroupId: string;

function open(id = newId(), patch: { title?: string | null; note?: string } = {}) {
  return service.runs.upsert(adminId, id, { listId, ...patch });
}

describe("checklist runs", () => {
  beforeEach(async () => {
    ({ adminId, testerId } = await resetLists());
    listId = seedList(service, adminId, "checklist");
    itemId = seedItem(service, adminId, listId, "Altijd");
    dailyGroupId = newId();
    service.catalog.upsertGroup(adminId, dailyGroupId, { listId, name: "Dagelijks", schedule: "daily" });
    dailyItemId = newId();
    service.items.upsertItem(adminId, dailyItemId, { listId, title: "Elke dag", groupId: dailyGroupId });
  });

  it("creates and upserts a run idempotently", () => {
    const id = newId();
    const run = open(id, { title: "Klant A", note: "n" });
    expect(run).toMatchObject({
      id,
      listId,
      title: "Klant A",
      note: "n",
      finishedAt: null,
      snapshot: null,
      checks: [],
    });
    expect(open(id, { title: "Klant A" })).toEqual(run);
    expect(service.runs.upsert(adminId, id, { note: "later", title: null })).toMatchObject({
      note: "later",
      title: null,
    });
  });

  it("allows one open run per list and rejects other kinds", () => {
    open();
    expectError(() => open(), "lists.runOpen");
    expectError(
      () => service.runs.upsert(adminId, newId(), { listId: seedList(service, adminId, "wishlist") }),
      "lists.runNeedsChecklist",
    );
    expectError(() => service.runs.upsert(adminId, newId(), {}), "lists.createIncomplete");
    const other = seedList(service, adminId, "checklist");
    expect(service.runs.upsert(adminId, newId(), { listId: other }).listId).toBe(other);
  });

  it("checks idempotently, unchecks, and validates days by schedule", () => {
    const run = open();
    const first = service.runs.setCheck(adminId, run.id, { itemId, day: "", checked: true });
    expect(first.checks).toEqual([{ itemId, day: "" }]);
    expect(service.runs.setCheck(adminId, run.id, { itemId, day: "", checked: true }).checks.length).toBe(1);
    expectError(
      () => service.runs.setCheck(adminId, run.id, { itemId, day: "2026-01-05", checked: true }),
      "lists.invalidDay",
    );
    expectError(
      () => service.runs.setCheck(adminId, run.id, { itemId: dailyItemId, day: "", checked: true }),
      "lists.invalidDay",
    );
    expectError(
      () => service.runs.setCheck(adminId, run.id, { itemId: dailyItemId, day: "2026-02-30", checked: true }),
      "lists.invalidDay",
    );
    service.runs.setCheck(adminId, run.id, { itemId: dailyItemId, day: "2026-01-05", checked: true });
    const both = service.runs.setCheck(adminId, run.id, { itemId: dailyItemId, day: "2026-01-06", checked: true });
    expect(both.checks.length).toBe(3);
    const less = service.runs.setCheck(adminId, run.id, { itemId, day: "", checked: false });
    expect(less.checks).toEqual([
      { itemId: dailyItemId, day: "2026-01-05" },
      { itemId: dailyItemId, day: "2026-01-06" },
    ]);
    expect(service.runs.setCheck(adminId, run.id, { itemId, day: "", checked: false }).checks.length).toBe(2);
  });

  it("rejects items from another list, unknown items and unknown runs", () => {
    const run = open();
    const foreign = seedItem(service, adminId, seedList(service, adminId, "checklist"));
    expectError(
      () => service.runs.setCheck(adminId, run.id, { itemId: foreign, day: "", checked: true }),
      "lists.itemListMismatch",
    );
    expectError(
      () => service.runs.setCheck(adminId, run.id, { itemId: newId(), day: "", checked: true }),
      "lists.itemNotFound",
    );
    expectError(() => service.runs.setCheck(adminId, newId(), { itemId, day: "", checked: true }), "lists.runNotFound");
  });

  it("finishes with a snapshot that survives later edits and rejects checks afterwards", () => {
    const run = open();
    service.runs.setCheck(adminId, run.id, { itemId, day: "", checked: true });
    const finished = service.runs.upsert(adminId, run.id, { finished: true });
    expect(finished.finishedAt).not.toBeNull();
    expect(finished.snapshot).toEqual([
      { name: null, items: [{ title: "Altijd", checked: true }] },
      { name: "Dagelijks", items: [{ title: "Elke dag", checked: false }] },
    ]);
    service.items.upsertItem(adminId, itemId, { title: "Hernoemd" });
    service.catalog.upsertGroup(adminId, dailyGroupId, { name: "Anders" });
    service.lifecycle.remove(adminId, "items", dailyItemId);
    const stored = service.overview.snapshot(adminId).runs.find((r) => r.id === run.id);
    expect(stored?.snapshot).toEqual(finished.snapshot);
    expectError(() => service.runs.setCheck(adminId, run.id, { itemId, day: "", checked: false }), "lists.runFinished");
    expect(service.runs.upsert(adminId, run.id, { finished: true }).finishedAt).toBe(finished.finishedAt);
  });

  it("starts a fresh run after finishing and reopens only when none is open", () => {
    const first = open();
    service.runs.upsert(adminId, first.id, { finished: true });
    const second = open();
    expectError(() => service.runs.upsert(adminId, first.id, { finished: false }), "lists.runOpen");
    service.runs.upsert(adminId, second.id, { finished: true });
    const reopened = service.runs.upsert(adminId, first.id, { finished: false });
    expect(reopened).toMatchObject({ finishedAt: null, snapshot: null });
    service.runs.setCheck(adminId, first.id, { itemId, day: "", checked: true });
  });

  it("can create a run that is finished at once", () => {
    const run = service.runs.upsert(adminId, newId(), { listId, finished: true });
    expect(run.finishedAt).not.toBeNull();
    expect(run.snapshot?.length).toBe(2);
    expect(open().finishedAt).toBeNull();
  });

  it("enforces ownership on runs and checks, including create with a taken id", () => {
    const run = open();
    expectError(() => service.runs.upsert(testerId, run.id, { note: "x" }), "lists.runNotFound");
    expectError(() => service.runs.upsert(testerId, run.id, { listId }), "lists.runNotFound");
    expectError(() => service.runs.upsert(testerId, newId(), { listId }), "lists.listNotFound");
    const mine = seedList(service, testerId, "checklist");
    expectError(() => service.runs.upsert(testerId, run.id, { listId: mine }), "lists.runNotFound");
    expectError(() => service.runs.setCheck(testerId, run.id, { itemId, day: "", checked: true }), "lists.runNotFound");
    expect(service.overview.snapshot(testerId).runs).toEqual([]);
  });

  it("limits the snapshot to open runs and the 50 newest finished ones", () => {
    const open1 = open();
    service.runs.upsert(adminId, open1.id, { finished: true });
    for (let i = 0; i < 52; i++) service.runs.upsert(adminId, newId(), { listId, finished: true });
    const current = open();
    const runs = service.overview.snapshot(adminId).runs.filter((r) => r.listId === listId);
    expect(runs.filter((r) => r.finishedAt === null).map((r) => r.id)).toEqual([current.id]);
    expect(runs.filter((r) => r.finishedAt !== null).length).toBe(50);
  });
});
