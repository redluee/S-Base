import { describe, expect, it } from "bun:test";
import { createRunActions } from "./actions-runs";
import { createWriteActions, type ActionContext } from "./actions-write";
import { createListsEngine } from "./engine/engine";
import { memoryStorage } from "@/lib/offline-storage";
import { buildIndex } from "./engine/selectors";
import type { UndoEntry } from "./store-types";

function setup() {
  const engine = createListsEngine({
    api: {
      snapshot: async () => ({ lists: [], groups: [], items: [], runs: [] }),
      put: async () => ({}) as never,
      remove: async () => ({ success: true }) as never,
      restore: async () => ({}) as never,
      check: async () => ({}) as never,
    },
    storage: memoryStorage(),
    isOnline: () => false,
  });
  const undo: UndoEntry[] = [];
  const ctx: ActionContext = { commit: engine.commit, data: () => engine.getState().data, pushUndo: (e) => undo.push(e) };
  return { engine, undo, write: createWriteActions(ctx), runs: createRunActions(ctx), index: () => buildIndex(engine.getState().data) };
}

describe("write actions", () => {
  it("creates lists, groups and many items in order", () => {
    const { write, index, engine } = setup();
    const list = write.createList({ name: "Boeken", kind: "collection", color: "teal", icon: "book" });
    expect(list.style).toBe("plain");
    const group = write.createGroup(list.id, { name: "Romans" });
    const items = write.createItems(list.id, [{ title: "A", groupId: group.id }, { title: "B", groupId: group.id }, { title: "C" }]);
    expect(index().itemsOf(list.id, group.id).map((i) => i.title)).toEqual(["A", "B"]);
    expect(items[0].position).toBeLessThan(items[1].position);
    expect(engine.getState().pending).toBe(true);
  });

  it("creates a checklist without a style and keeps position order across calls", () => {
    const { write, index } = setup();
    const list = write.createList({ name: "Start", kind: "checklist", color: "sky", icon: "folder" });
    expect(list.style).toBeNull();
    write.createItem(list.id, { title: "een" });
    write.createItem(list.id, { title: "twee" });
    write.createItem(list.id, { title: "nul", at: "start" });
    expect(index().itemsOf(list.id).map((i) => i.title)).toEqual(["nul", "een", "twee"]);
  });

  it("removes with an undo bundle that restores the row", () => {
    const { write, undo, index } = setup();
    const list = write.createList({ name: "X", kind: "wishlist", color: "coral", icon: "heart" });
    const item = write.createItem(list.id, { title: "Lamp" });
    write.remove("items", item.id);
    expect(index().item(item.id)).toBeUndefined();
    const entry = undo[0];
    if (entry.kind !== "delete") throw new Error("expected a delete entry");
    write.restore(entry.entity, entry.id, entry.bundle);
    expect(index().item(item.id)?.title).toBe("Lamp");
  });

  it("moves rows by neighbours and between groups", () => {
    const { write, index } = setup();
    const list = write.createList({ name: "X", kind: "collection", color: "coral", icon: "heart" });
    const g = write.createGroup(list.id, { name: "G" });
    const [a, b, c] = write.createItems(list.id, [{ title: "a" }, { title: "b" }, { title: "c" }]);
    write.move("items", c.id, { afterId: null, beforeId: a.id });
    expect(index().itemsOf(list.id).map((i) => i.title)).toEqual(["c", "a", "b"]);
    write.moveItem(b.id, g.id);
    expect(index().itemsOf(list.id, g.id).map((i) => i.title)).toEqual(["b"]);
  });

  it("completes with undo information and reopens", () => {
    const { write, undo, index } = setup();
    const list = write.createList({ name: "X", kind: "wishlist", color: "coral", icon: "heart" });
    const item = write.createItem(list.id, { title: "Lamp" });
    write.complete(item.id);
    expect(index().item(item.id)?.status).toBe("done");
    expect(undo[0]).toMatchObject({ kind: "status", from: "open" });
    write.reopen(item.id);
    expect(index().item(item.id)?.doneAt).toBeNull();
  });
});

describe("run actions", () => {
  it("starts a run on the first tick, toggles checks and starts a clean round", () => {
    const { write, runs, index } = setup();
    const list = write.createList({ name: "Week", kind: "checklist", color: "teal", icon: "folder" });
    const item = write.createItem(list.id, { title: "Ramen" });
    runs.toggleCheck(list.id, item.id);
    const run = index().openRun(list.id);
    expect(run?.checks).toEqual([{ itemId: item.id, day: "" }]);
    runs.toggleCheck(list.id, item.id);
    expect(index().openRun(list.id)?.checks).toEqual([]);
    runs.toggleCheck(list.id, item.id);
    const next = runs.newRun(list.id, "Klant");
    expect(next.id).not.toBe(run?.id);
    expect(index().finishedRuns(list.id)[0].snapshot).toEqual([{ name: null, items: [{ title: "Ramen", checked: true }] }]);
    expect(index().openRun(list.id)?.title).toBe("Klant");
  });
});
