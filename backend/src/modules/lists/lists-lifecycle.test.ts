import { beforeEach, describe, expect, it } from "bun:test";
import { ListsService } from ".";
import { expectError, newId, resetLists, seedItem, seedList } from "./lists-test-helpers";

const service = new ListsService();
let adminId: number;
let testerId: number;

describe("soft delete and restore", () => {
  beforeEach(async () => {
    ({ adminId, testerId } = await resetLists());
  });

  it("deletes idempotently and restores a list", () => {
    const listId = seedList(service, adminId);
    expect(service.lifecycle.remove(adminId, "lists", listId)).toEqual({ success: true });
    expect(service.lifecycle.remove(adminId, "lists", listId)).toEqual({ success: true });
    expect(service.overview.snapshot(adminId).lists).toEqual([]);
    expect(service.lifecycle.restore(adminId, "lists", listId)).toMatchObject({ id: listId, name: "Voorbeeld" });
    expect(service.overview.snapshot(adminId).lists.length).toBe(1);
  });

  it("hides the children of a deleted parent and brings them back with it", () => {
    const listId = seedList(service, adminId);
    const itemId = seedItem(service, adminId, listId);
    service.items.upsertOption(adminId, newId(), { itemId, title: "Optie" });
    service.lifecycle.remove(adminId, "lists", listId);
    expect(service.overview.snapshot(adminId)).toEqual({ lists: [], groups: [], items: [], runs: [] });
    service.lifecycle.restore(adminId, "lists", listId);
    const snapshot = service.overview.snapshot(adminId);
    expect(snapshot.items.length).toBe(1);
    expect(snapshot.items[0].options.length).toBe(1);
  });

  it("hides the options of a deleted item and keeps a restored option under a deleted item hidden", () => {
    const listId = seedList(service, adminId);
    const itemId = seedItem(service, adminId, listId);
    const option = service.items.upsertOption(adminId, newId(), { itemId, title: "Optie" });
    service.lifecycle.remove(adminId, "items", itemId);
    expect(service.overview.snapshot(adminId).items).toEqual([]);
    service.lifecycle.remove(adminId, "options", option.id);
    service.lifecycle.restore(adminId, "options", option.id);
    expect(service.overview.snapshot(adminId).items).toEqual([]);
    const item = service.lifecycle.restore(adminId, "items", itemId);
    expect(item).toMatchObject({ id: itemId, options: [{ id: option.id }] });
  });

  it("refuses new children under deleted parents", () => {
    const listId = seedList(service, adminId);
    const itemId = seedItem(service, adminId, listId);
    service.lifecycle.remove(adminId, "items", itemId);
    expectError(() => service.items.upsertOption(adminId, newId(), { itemId, title: "x" }), "lists.itemNotFound");
    service.lifecycle.remove(adminId, "lists", listId);
    expectError(() => service.items.upsertItem(adminId, newId(), { listId, title: "x" }), "lists.listNotFound");
  });

  it("keeps the items of a deleted group and does not bring them back on restore", () => {
    const listId = seedList(service, adminId);
    const groupId = newId();
    service.catalog.upsertGroup(adminId, groupId, { listId, name: "Groep" });
    const itemId = newId();
    service.items.upsertItem(adminId, itemId, { listId, title: "x", groupId });
    service.lifecycle.remove(adminId, "groups", groupId);
    let snapshot = service.overview.snapshot(adminId);
    expect(snapshot.groups).toEqual([]);
    expect(snapshot.items[0].groupId).toBeNull();
    expect(service.lifecycle.restore(adminId, "groups", groupId)).toMatchObject({ id: groupId });
    snapshot = service.overview.snapshot(adminId);
    expect(snapshot.groups.length).toBe(1);
    expect(snapshot.items[0].groupId).toBeNull();
    service.lifecycle.remove(adminId, "groups", groupId);
    expectError(() => service.items.upsertItem(adminId, itemId, { groupId }), "lists.groupNotFound");
  });

  it("puts a restored item back in its group, or outside it when the group is gone", () => {
    const listId = seedList(service, adminId);
    const groupId = newId();
    service.catalog.upsertGroup(adminId, groupId, { listId, name: "Groep" });
    const [first, second] = [newId(), newId()];
    for (const id of [first, second]) {
      service.items.upsertItem(adminId, id, { listId, title: "x", groupId });
      service.lifecycle.remove(adminId, "items", id);
    }
    service.lifecycle.remove(adminId, "groups", groupId);
    expect(service.lifecycle.restore(adminId, "items", first)).toMatchObject({ groupId: null });
    service.lifecycle.restore(adminId, "groups", groupId);
    expect(service.lifecycle.restore(adminId, "items", second)).toMatchObject({ groupId });
    expect(service.lifecycle.restore(adminId, "items", first)).toMatchObject({ groupId: null });
  });

  it("deletes and restores runs, keeping at most one open run", () => {
    const listId = seedList(service, adminId, "checklist");
    const run = service.runs.upsert(adminId, newId(), { listId });
    service.lifecycle.remove(adminId, "runs", run.id);
    expect(service.overview.snapshot(adminId).runs).toEqual([]);
    const next = service.runs.upsert(adminId, newId(), { listId });
    expectError(() => service.lifecycle.restore(adminId, "runs", run.id), "lists.runOpen");
    service.lifecycle.remove(adminId, "runs", next.id);
    expect(service.lifecycle.restore(adminId, "runs", run.id)).toMatchObject({ id: run.id, finishedAt: null });
    expectError(
      () => service.runs.setCheck(adminId, next.id, { itemId: newId(), day: "", checked: true }),
      "lists.runNotFound",
    );
  });

  it("answers not found for unknown ids and for other users, for every entity", () => {
    const listId = seedList(service, adminId, "checklist");
    const groupId = newId();
    service.catalog.upsertGroup(adminId, groupId, { listId, name: "G" });
    const itemId = seedItem(service, adminId, listId);
    const optionId = newId();
    service.items.upsertOption(adminId, optionId, { itemId, title: "O" });
    const runId = newId();
    service.runs.upsert(adminId, runId, { listId });
    const keys = {
      lists: ["lists.listNotFound", listId],
      groups: ["lists.groupNotFound", groupId],
      items: ["lists.itemNotFound", itemId],
      options: ["lists.optionNotFound", optionId],
      runs: ["lists.runNotFound", runId],
    } as const;
    for (const [entity, [key, id]] of Object.entries(keys) as [keyof typeof keys, readonly [string, string]][]) {
      expectError(() => service.lifecycle.remove(testerId, entity, id), key);
      expectError(() => service.lifecycle.restore(testerId, entity, id), key);
      expectError(() => service.lifecycle.remove(adminId, entity, newId()), key);
      expectError(() => service.lifecycle.restore(adminId, entity, newId()), key);
    }
    expect(service.overview.snapshot(adminId).items.length).toBe(1);
  });
});
