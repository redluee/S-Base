import { describe, expect, it } from "bun:test";
import { applyAll, applyOp } from "./apply";
import { bundleOf } from "./bundle";
import { makeData, makeGroup, makeItem, makeList, makeOption, makeRun } from "./test-data";

const NOW = "2026-03-01T09:00:00.000Z";

describe("applyOp put", () => {
  it("creates a list with defaults and patches it later", () => {
    const created = applyOp(
      makeData(),
      { entity: "lists", id: "L1", kind: "put", body: { name: "Boeken", kind: "collection", style: "plain", position: 2 } },
      NOW,
    );
    expect(created.lists[0]).toMatchObject({ id: "L1", name: "Boeken", style: "plain", icon: "folder", position: 2 });
    const patched = applyOp(created, { entity: "lists", id: "L1", kind: "put", body: { name: "Leesvoer" } }, NOW);
    expect(patched.lists[0].name).toBe("Leesvoer");
    expect(patched.lists[0].kind).toBe("collection");
  });

  it("ignores a create that lacks required fields", () => {
    const data = makeData();
    expect(applyOp(data, { entity: "items", id: "I1", kind: "put", body: { title: "x" } }, NOW)).toBe(data);
  });

  it("sets and clears doneAt with the status", () => {
    const list = makeList();
    const item = makeItem(list.id);
    const done = applyOp(makeData({ lists: [list], items: [item] }), { entity: "items", id: item.id, kind: "put", body: { status: "done" } }, NOW);
    expect(done.items[0].doneAt).toBe(NOW);
    const open = applyOp(done, { entity: "items", id: item.id, kind: "put", body: { status: "open" } }, NOW);
    expect(open.items[0].doneAt).toBeNull();
  });

  it("creates options inside their item and lets one choice win", () => {
    const list = makeList();
    const item = makeItem(list.id);
    const first = makeOption(item.id, { verdict: "chosen" });
    const base = makeData({ lists: [list], items: [{ ...item, options: [first] }] });
    const next = applyOp(base, { entity: "options", id: "O2", kind: "put", body: { itemId: item.id, title: "B", verdict: "chosen" } }, NOW);
    const options = next.items[0].options;
    expect(options.find((o) => o.id === first.id)?.verdict).toBe("open");
    expect(options.find((o) => o.id === "O2")?.verdict).toBe("chosen");
  });

  it("finishes a run with a snapshot and reopens it", () => {
    const list = makeList({ kind: "checklist" });
    const group = makeGroup(list.id, { name: "Ochtend" });
    const a = makeItem(list.id, { title: "Raam", groupId: group.id });
    const b = makeItem(list.id, { title: "Deur", groupId: group.id, position: 1 });
    const run = makeRun(list.id, { checks: [{ itemId: a.id, day: "" }] });
    const base = makeData({ lists: [list], groups: [group], items: [a, b], runs: [run] });
    const finished = applyOp(base, { entity: "runs", id: run.id, kind: "put", body: { finished: true } }, NOW);
    expect(finished.runs[0].finishedAt).toBe(NOW);
    expect(finished.runs[0].snapshot).toEqual([
      { name: "Ochtend", items: [{ title: "Raam", checked: true }, { title: "Deur", checked: false }] },
    ]);
    const reopened = applyOp(finished, { entity: "runs", id: run.id, kind: "put", body: { finished: false } }, NOW);
    expect(reopened.runs[0]).toMatchObject({ finishedAt: null, snapshot: null });
  });
});

describe("applyOp delete and restore", () => {
  it("deleting a group frees its items, restoring brings the group back", () => {
    const list = makeList();
    const group = makeGroup(list.id);
    const item = makeItem(list.id, { groupId: group.id });
    const base = makeData({ lists: [list], groups: [group], items: [item] });
    const bundle = bundleOf(base, "groups", group.id);
    const gone = applyOp(base, { entity: "groups", id: group.id, kind: "delete", body: null }, NOW);
    expect(gone.groups).toHaveLength(0);
    expect(gone.items[0].groupId).toBeNull();
    const back = applyOp(gone, { entity: "groups", id: group.id, kind: "restore", body: bundle! }, NOW);
    expect(back.groups).toHaveLength(1);
  });

  it("deleting a list hides everything below and restore returns it", () => {
    const list = makeList();
    const item = makeItem(list.id);
    const run = makeRun(list.id);
    const base = makeData({ lists: [list], items: [item], runs: [run] });
    const bundle = bundleOf(base, "lists", list.id)!;
    const gone = applyOp(base, { entity: "lists", id: list.id, kind: "delete", body: null }, NOW);
    expect(gone).toEqual(makeData());
    expect(applyOp(gone, { entity: "lists", id: list.id, kind: "restore", body: bundle }, NOW)).toEqual(base);
  });

  it("restores a deleted option into its item", () => {
    const list = makeList();
    const item = makeItem(list.id);
    const option = makeOption(item.id, { title: "Variant" });
    const base = makeData({ lists: [list], items: [{ ...item, options: [option] }] });
    const bundle = bundleOf(base, "options", option.id)!;
    const gone = applyOp(base, { entity: "options", id: option.id, kind: "delete", body: null }, NOW);
    expect(gone.items[0].options).toHaveLength(0);
    expect(applyOp(gone, { entity: "options", id: option.id, kind: "restore", body: bundle }, NOW).items[0].options).toEqual([option]);
  });
});

describe("applyOp check", () => {
  it("adds and removes a check, ignoring finished runs", () => {
    const list = makeList({ kind: "checklist" });
    const run = makeRun(list.id);
    const base = makeData({ lists: [list], runs: [run] });
    const on = applyOp(base, { entity: "runs", id: run.id, kind: "check", body: { itemId: "i", day: "2026-03-01", checked: true } }, NOW);
    expect(on.runs[0].checks).toEqual([{ itemId: "i", day: "2026-03-01" }]);
    const off = applyAll(on, [{ entity: "runs", id: run.id, kind: "check", body: { itemId: "i", day: "2026-03-01", checked: false } }], NOW);
    expect(off.runs[0].checks).toEqual([]);
    const finished = makeData({ runs: [{ ...run, finishedAt: NOW }] });
    expect(applyOp(finished, { entity: "runs", id: run.id, kind: "check", body: { itemId: "i", day: "", checked: true } }, NOW)).toEqual(finished);
  });
});
