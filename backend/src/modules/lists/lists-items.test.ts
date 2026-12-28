import { beforeEach, describe, expect, it } from "bun:test";
import { ListsService } from ".";
import { expectError, newId, resetLists, seedItem, seedList } from "./lists-test-helpers";

const service = new ListsService();
let adminId: number;
let testerId: number;
let listId: string;

describe("items and options", () => {
  beforeEach(async () => {
    ({ adminId, testerId } = await resetLists());
    listId = seedList(service, adminId);
  });

  it("creates an item with defaults and upserts idempotently", () => {
    const id = newId();
    const item = service.items.upsertItem(adminId, id, { listId, title: "  Broodrooster ", url: "shop.example.com/a" });
    expect(item).toMatchObject({
      id,
      listId,
      groupId: null,
      title: "Broodrooster",
      note: "",
      author: null,
      url: "https://shop.example.com/a",
      priceCents: null,
      status: "open",
      doneAt: null,
      imageUrl: null,
      options: [],
    });
    expect(
      service.items.upsertItem(adminId, id, { listId, title: "Broodrooster", url: "https://shop.example.com/a" }),
    ).toEqual(item);
    expect(service.overview.snapshot(adminId).items.length).toBe(1);
  });

  it("validates create and patch fields", () => {
    expectError(() => service.items.upsertItem(adminId, newId(), { title: "x" }), "lists.createIncomplete");
    expectError(() => service.items.upsertItem(adminId, newId(), { listId }), "lists.createIncomplete");
    expectError(() => service.items.upsertItem(adminId, newId(), { listId, title: " " }), "lists.titleRequired");
    expectError(
      () => service.items.upsertItem(adminId, newId(), { listId, title: "x".repeat(2001) }),
      "lists.titleTooLong",
    );
    expectError(
      () => service.items.upsertItem(adminId, newId(), { listId, title: "x", note: "x".repeat(20_001) }),
      "lists.noteTooLong",
    );
    expectError(
      () => service.items.upsertItem(adminId, newId(), { listId, title: "x", author: "x".repeat(121) }),
      "lists.authorTooLong",
    );
    expectError(
      () => service.items.upsertItem(adminId, newId(), { listId, title: "x", url: "javascript:alert(1)" }),
      "lists.invalidUrl",
    );
    expectError(
      () => service.items.upsertItem(adminId, newId(), { listId, title: "x", priceCents: -1 }),
      "lists.invalidPrice",
    );
    expectError(
      () => service.items.upsertItem(adminId, newId(), { listId, title: "x", priceCents: 1.5 }),
      "lists.invalidPrice",
    );
    expectError(
      () => service.items.upsertItem(adminId, newId(), { listId, title: "x", priceCents: 100_000_001 }),
      "lists.invalidPrice",
    );
    expectError(
      () => service.items.upsertItem(adminId, newId(), { listId, title: "x", priceMaxCents: 500 }),
      "lists.invalidPrice",
    );
    expectError(
      () => service.items.upsertItem(adminId, newId(), { listId, title: "x", priceCents: 500, priceMaxCents: 100 }),
      "lists.invalidPrice",
    );
  });

  it("stores price ranges and clears the maximum with the price", () => {
    const id = newId();
    const item = service.items.upsertItem(adminId, id, { listId, title: "x", priceCents: 3000, priceMaxCents: 8000 });
    expect([item.priceCents, item.priceMaxCents]).toEqual([3000, 8000]);
    const cleared = service.items.upsertItem(adminId, id, { priceCents: null });
    expect([cleared.priceCents, cleared.priceMaxCents]).toEqual([null, null]);
  });

  it("stores, keeps and clears the page", () => {
    const id = newId();
    expect(service.items.upsertItem(adminId, id, { listId, title: "x", status: "busy" }).page).toBeNull();
    expect(service.items.upsertItem(adminId, id, { page: 123 }).page).toBe(123);
    expect(service.items.upsertItem(adminId, id, { title: "y" }).page).toBe(123);
    expect(service.overview.snapshot(adminId).items[0].page).toBe(123);
    for (const page of [0, -1, 1.5, 100_000]) {
      expectError(() => service.items.upsertItem(adminId, id, { page }), "lists.invalidPage");
    }
    expect(service.items.upsertItem(adminId, id, { page: null }).page).toBeNull();
  });

  it("sets doneAt when done and clears it for any other status", () => {
    const id = newId();
    service.items.upsertItem(adminId, id, { listId, title: "x" });
    const done = service.items.upsertItem(adminId, id, { status: "done" });
    expect(done.doneAt).not.toBeNull();
    expect(service.items.upsertItem(adminId, id, { status: "done" }).doneAt).toBe(done.doneAt);
    expect(service.items.upsertItem(adminId, id, { status: "busy" }).doneAt).toBeNull();
    expect(service.items.upsertItem(adminId, newId(), { listId, title: "y", status: "done" }).doneAt).not.toBeNull();
  });

  it("keeps the list fixed and checks the group", () => {
    const id = seedItem(service, adminId, listId);
    expectError(
      () => service.items.upsertItem(adminId, id, { listId: seedList(service, adminId) }),
      "lists.parentImmutable",
    );
    expectError(() => service.items.upsertItem(adminId, id, { groupId: newId() }), "lists.groupNotFound");
    const groupId = newId();
    service.catalog.upsertGroup(adminId, groupId, { listId, name: "Voor mij" });
    expect(service.items.upsertItem(adminId, id, { groupId }).groupId).toBe(groupId);
    expect(service.items.upsertItem(adminId, id, { groupId: null }).groupId).toBeNull();
  });

  it("enforces ownership on items, including create with a taken id", () => {
    const id = seedItem(service, adminId, listId);
    expectError(() => service.items.upsertItem(testerId, id, { title: "x" }), "lists.itemNotFound");
    expectError(() => service.items.upsertItem(testerId, id, { listId, title: "x" }), "lists.itemNotFound");
    expectError(() => service.items.upsertItem(testerId, newId(), { listId, title: "x" }), "lists.listNotFound");
    const mine = seedList(service, testerId);
    expectError(() => service.items.upsertItem(testerId, id, { listId: mine, title: "x" }), "lists.itemNotFound");
    expect(service.overview.snapshot(testerId).items).toEqual([]);
    expect(service.overview.snapshot(adminId).items[0].title).toBe("Item");
  });

  it("creates options in order and enforces ownership on them", () => {
    const itemId = seedItem(service, adminId, listId);
    const a = service.items.upsertOption(adminId, newId(), {
      itemId,
      title: "A",
      priceCents: 500,
      url: "shop.example.com",
    });
    const b = service.items.upsertOption(adminId, newId(), { itemId, title: "B" });
    expect(a).toMatchObject({
      itemId,
      verdict: "open",
      priceCents: 500,
      url: "https://shop.example.com/",
      imageUrl: null,
    });
    expect(b.position).toBeGreaterThan(a.position);
    expect(service.items.upsertOption(adminId, a.id, { title: "A", itemId })).toMatchObject({ id: a.id, title: "A" });
    expectError(() => service.items.upsertOption(adminId, newId(), { title: "x" }), "lists.createIncomplete");
    expectError(() => service.items.upsertOption(adminId, newId(), { itemId }), "lists.createIncomplete");
    expectError(
      () => service.items.upsertOption(adminId, a.id, { itemId: seedItem(service, adminId, listId) }),
      "lists.parentImmutable",
    );
    expectError(() => service.items.upsertOption(testerId, a.id, { title: "x" }), "lists.optionNotFound");
    expectError(() => service.items.upsertOption(testerId, a.id, { itemId, title: "x" }), "lists.optionNotFound");
    expectError(() => service.items.upsertOption(testerId, newId(), { itemId, title: "x" }), "lists.itemNotFound");
    expect(
      service.overview
        .snapshot(adminId)
        .items.find((i) => i.id === itemId)
        ?.options.map((o) => o.title),
    ).toEqual(["A", "B"]);
  });

  it("choosing an option releases the previous choice and does not complete the wish", () => {
    const itemId = seedItem(service, adminId, listId);
    const a = service.items.upsertOption(adminId, newId(), { itemId, title: "A", verdict: "chosen" });
    const b = service.items.upsertOption(adminId, newId(), { itemId, title: "B", verdict: "rejected" });
    const c = service.items.upsertOption(adminId, newId(), { itemId, title: "C" });
    service.items.upsertOption(adminId, c.id, { verdict: "chosen" });
    const options = service.overview.snapshot(adminId).items[0].options;
    expect(Object.fromEntries(options.map((o) => [o.title, o.verdict]))).toEqual({
      A: "open",
      B: "rejected",
      C: "chosen",
    });
    expect(options.find((o) => o.id === a.id)?.verdict).toBe("open");
    expect(options.find((o) => o.id === b.id)?.verdict).toBe("rejected");
    const item = service.overview.snapshot(adminId).items[0];
    expect(item.status).toBe("open");
    expect(item.doneAt).toBeNull();
    service.items.upsertOption(adminId, newId(), { itemId, title: "D", verdict: "chosen" });
    const after = service.overview.snapshot(adminId).items[0].options;
    expect(after.filter((o) => o.verdict === "chosen").map((o) => o.title)).toEqual(["D"]);
  });

  it("only releases siblings of the same wish", () => {
    const one = seedItem(service, adminId, listId);
    const two = seedItem(service, adminId, listId);
    const a = service.items.upsertOption(adminId, newId(), { itemId: one, title: "A", verdict: "chosen" });
    service.items.upsertOption(adminId, newId(), { itemId: two, title: "B", verdict: "chosen" });
    expect(service.overview.snapshot(adminId).items.find((i) => i.id === one)?.options[0]).toMatchObject({
      id: a.id,
      verdict: "chosen",
    });
  });
});
