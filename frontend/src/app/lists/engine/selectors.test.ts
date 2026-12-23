import { describe, expect, it } from "bun:test";
import { tilePreview, quoteOfTheDay } from "./previews";
import { searchAll } from "./search";
import { buildIndex } from "./selectors";
import { makeData, makeGroup, makeItem, makeList, makeOption, makeRun } from "./test-data";

describe("buildIndex", () => {
  it("sorts by position and separates ungrouped items", () => {
    const list = makeList({ kind: "checklist" });
    const g1 = makeGroup(list.id, { position: 2 });
    const g0 = makeGroup(list.id, { position: 1 });
    const a = makeItem(list.id, { title: "a", position: 3 });
    const b = makeItem(list.id, { title: "b", position: 1, groupId: g1.id });
    const c = makeItem(list.id, { title: "c", position: 2 });
    const index = buildIndex(makeData({ lists: [list], groups: [g1, g0], items: [a, b, c] }));
    expect(index.groupsOf(list.id).map((g) => g.id)).toEqual([g0.id, g1.id]);
    expect(index.itemsOf(list.id).map((i) => i.title)).toEqual(["b", "c", "a"]);
    expect(index.itemsOf(list.id, null).map((i) => i.title)).toEqual(["c", "a"]);
    expect(index.itemsOf(list.id, g1.id).map((i) => i.title)).toEqual(["b"]);
  });

  it("finds the open run and the finished ones newest first", () => {
    const list = makeList({ kind: "checklist" });
    const open = makeRun(list.id);
    const old = makeRun(list.id, { finishedAt: "2026-01-02T00:00:00Z" });
    const recent = makeRun(list.id, { finishedAt: "2026-02-02T00:00:00Z" });
    const index = buildIndex(makeData({ lists: [list], runs: [old, open, recent] }));
    expect(index.openRun(list.id)?.id).toBe(open.id);
    expect(index.finishedRuns(list.id).map((r) => r.id)).toEqual([recent.id, old.id]);
  });
});

describe("searchAll", () => {
  const list = makeList({ name: "Keuken" });
  const item = makeItem(list.id, { title: "Broodrooster", note: "Roestvrij staal", author: "Piet" });
  const option = makeOption(item.id, { title: "Model Zeta" });
  const index = buildIndex(makeData({ lists: [list], items: [{ ...item, options: [option] }] }));

  it("matches titles, notes, authors and options ignoring case and accents", () => {
    expect(searchAll(index, "BROOD")[0].hits.map((h) => h.kind)).toEqual(["item"]);
    expect(searchAll(index, "roestvrij staal")[0].hits[0].id).toBe(item.id);
    expect(searchAll(index, "piet")[0].hits[0].id).toBe(item.id);
    expect(searchAll(index, "zeta")[0].hits[0]).toMatchObject({ kind: "option", itemId: item.id });
    expect(searchAll(index, "keuken")[0].hits[0].kind).toBe("list");
  });

  it("returns nothing for empty or unknown queries", () => {
    expect(searchAll(index, "  ")).toEqual([]);
    expect(searchAll(index, "xyz")).toEqual([]);
  });
});

describe("tilePreview", () => {
  const now = new Date("2026-03-02T10:00:00+01:00");

  it("sums open wishes and takes up to three photos", () => {
    const list = makeList();
    const items = [1, 2, 3, 4].map((n) =>
      makeItem(list.id, { title: `w${n}`, position: n, priceCents: n * 1000, imageUrl: `/img/${n}.jpg` }),
    );
    items.push(makeItem(list.id, { status: "done", priceCents: 9999 }));
    items.push(makeItem(list.id, { title: "zonder prijs", position: 9 }));
    const preview = tilePreview(buildIndex(makeData({ lists: [list], items })), list, now);
    expect(preview).toMatchObject({ kind: "wishlist", open: 5, total: { min: 10000, max: 10000, unpriced: 1 } });
    expect(preview.kind === "wishlist" && preview.images).toEqual(["/img/1.jpg", "/img/2.jpg", "/img/3.jpg"]);
  });

  it("shows checklist progress and the next due item", () => {
    const list = makeList({ kind: "checklist" });
    const daily = makeGroup(list.id, { schedule: "daily", position: 0 });
    const never = makeGroup(list.id, { schedule: "tue", position: 1 });
    const a = makeItem(list.id, { title: "Eerste", groupId: daily.id, position: 0 });
    const b = makeItem(list.id, { title: "Tweede", groupId: daily.id, position: 1 });
    const c = makeItem(list.id, { title: "Dinsdag", groupId: never.id });
    const run = makeRun(list.id, { checks: [{ itemId: a.id, day: "2026-03-02" }] });
    const preview = tilePreview(buildIndex(makeData({ lists: [list], groups: [daily, never], items: [a, b, c], runs: [run] })), list, now);
    expect(preview).toMatchObject({ kind: "checklist", running: true, progress: { done: 1, total: 2 } });
    expect(preview.kind === "checklist" && preview.next?.title).toBe("Tweede");
  });

  it("rotates one quote per day", () => {
    const list = makeList({ kind: "collection", style: "quotes" });
    const items = ["a", "b", "c"].map((title, i) => makeItem(list.id, { title, position: i }));
    const today = quoteOfTheDay(items, now);
    expect(quoteOfTheDay(items, new Date("2026-03-02T22:00:00+01:00"))).toBe(today);
    expect(quoteOfTheDay(items, new Date("2026-03-03T10:00:00+01:00"))).not.toBe(today);
    expect(quoteOfTheDay([], now)).toBeNull();
  });

  it("summarises stages", () => {
    const list = makeList({ kind: "collection", style: "stages" });
    const items = [
      makeItem(list.id, { status: "busy", title: "bezig" }),
      makeItem(list.id, { status: "done", title: "klaar" }),
      makeItem(list.id, { status: "open", title: "wil" }),
    ];
    const preview = tilePreview(buildIndex(makeData({ lists: [list], items })), list, now);
    expect(preview.kind === "collection" && preview.busy.map((i) => i.title)).toEqual(["bezig"]);
    expect(preview.kind === "collection" && preview.count).toBe(2);
  });
});
