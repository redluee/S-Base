import { beforeEach, describe, expect, it } from "bun:test";
import { ListsService } from ".";
import { expectError, newId, resetLists, seedItem, seedList } from "./lists-test-helpers";

const service = new ListsService();
let adminId: number;
let testerId: number;

describe("lists and groups", () => {
  beforeEach(async () => {
    ({ adminId, testerId } = await resetLists());
  });

  it("upserts idempotently and patches the given fields only", () => {
    const id = newId();
    const created = service.catalog.upsertList(adminId, id, { kind: "wishlist", name: "  Wensen   thuis " });
    expect(created).toMatchObject({
      id,
      kind: "wishlist",
      style: null,
      name: "Wensen thuis",
      color: "blue",
      icon: "folder",
    });
    const again = service.catalog.upsertList(adminId, id, { kind: "wishlist", name: "Wensen thuis" });
    expect(again).toEqual(created);
    const patched = service.catalog.upsertList(adminId, id, { color: "coral", position: 9 });
    expect(patched).toEqual({ ...created, color: "coral", position: 9 });
    expect(service.overview.snapshot(adminId).lists.length).toBe(1);
    expect(service.catalog.upsertList(adminId, id, {})).toEqual(patched);
  });

  it("requires name and kind on create and validates the fields", () => {
    expectError(() => service.catalog.upsertList(adminId, newId(), { name: "x" }), "lists.createIncomplete");
    expectError(() => service.catalog.upsertList(adminId, newId(), { kind: "wishlist" }), "lists.createIncomplete");
    expectError(
      () => service.catalog.upsertList(adminId, newId(), { kind: "wishlist", name: "  " }),
      "lists.nameRequired",
    );
    expectError(
      () => service.catalog.upsertList(adminId, newId(), { kind: "wishlist", name: "x".repeat(61) }),
      "lists.nameTooLong",
    );
    expectError(
      () => service.catalog.upsertList(adminId, newId(), { kind: "wishlist", name: "x", position: Number.NaN }),
      "lists.invalidPosition",
    );
  });

  it("keeps kind fixed and style tied to collections", () => {
    const id = seedList(service, adminId, "checklist");
    expectError(() => service.catalog.upsertList(adminId, id, { kind: "wishlist" }), "lists.kindImmutable");
    expectError(() => service.catalog.upsertList(adminId, id, { style: "quotes" }), "lists.styleNotAllowed");
    expectError(
      () => service.catalog.upsertList(adminId, newId(), { kind: "wishlist", name: "x", style: "plain" }),
      "lists.styleNotAllowed",
    );
    const collection = service.catalog.upsertList(adminId, newId(), { kind: "collection", name: "Citaten" });
    expect(collection.style).toBe("plain");
    expect(service.catalog.upsertList(adminId, collection.id, { style: "quotes" }).style).toBe("quotes");
    expectError(() => service.catalog.upsertList(adminId, collection.id, { style: null }), "lists.styleRequired");
  });

  it("hides other users' lists and refuses to create with a taken id", () => {
    const id = seedList(service, adminId);
    expectError(() => service.catalog.upsertList(testerId, id, { name: "Mijn" }), "lists.listNotFound");
    expectError(
      () => service.catalog.upsertList(testerId, id, { kind: "wishlist", name: "Gekaapt" }),
      "lists.listNotFound",
    );
    expect(service.overview.snapshot(testerId).lists).toEqual([]);
    expect(service.overview.snapshot(adminId).lists[0].name).toBe("Voorbeeld");
  });

  it("creates groups, appends positions and keeps the list immutable", () => {
    const listId = seedList(service, adminId, "checklist");
    const id = newId();
    const a = service.catalog.upsertGroup(adminId, id, { listId, name: "Ochtend", schedule: "daily" });
    const b = service.catalog.upsertGroup(adminId, newId(), { listId, name: "Avond" });
    expect(a.schedule).toBe("daily");
    expect(b.schedule).toBe("always");
    expect(b.position).toBeGreaterThan(a.position);
    expect(service.catalog.upsertGroup(adminId, id, { schedule: "mon" }).schedule).toBe("mon");
    expectError(
      () => service.catalog.upsertGroup(adminId, id, { listId: seedList(service, adminId) }),
      "lists.parentImmutable",
    );
    expectError(() => service.catalog.upsertGroup(adminId, newId(), { name: "x" }), "lists.createIncomplete");
    expectError(() => service.catalog.upsertGroup(adminId, newId(), { listId, name: "" }), "lists.nameRequired");
  });

  it("enforces ownership on groups, including create with a taken id and a foreign list", () => {
    const listId = seedList(service, adminId, "checklist");
    const groupId = newId();
    service.catalog.upsertGroup(adminId, groupId, { listId, name: "Eigen" });
    expectError(() => service.catalog.upsertGroup(testerId, groupId, { name: "x" }), "lists.groupNotFound");
    expectError(() => service.catalog.upsertGroup(testerId, groupId, { listId, name: "x" }), "lists.groupNotFound");
    expectError(() => service.catalog.upsertGroup(testerId, newId(), { listId, name: "x" }), "lists.listNotFound");
  });

  it("refuses groups under a deleted list and puts items in groups of the same list only", () => {
    const listId = seedList(service, adminId, "checklist");
    const other = seedList(service, adminId, "checklist");
    const groupId = newId();
    service.catalog.upsertGroup(adminId, groupId, { listId, name: "G" });
    const itemId = seedItem(service, adminId, other);
    expectError(() => service.items.upsertItem(adminId, itemId, { groupId }), "lists.groupListMismatch");
    service.lifecycle.remove(adminId, "lists", listId);
    expectError(() => service.catalog.upsertGroup(adminId, newId(), { listId, name: "x" }), "lists.listNotFound");
  });
});
