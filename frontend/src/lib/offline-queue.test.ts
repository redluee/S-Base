import { describe, expect, test } from "bun:test";
import { createOfflineQueue, mergedKeys, type QueuedChange } from "./offline-queue";
import { memoryStorage, readJson } from "./offline-storage";

interface Change extends QueuedChange {
  name: string;
}

const NAME = "queue";
const change = (name: string): Change => ({ key: name, name });

function twoTabs(...ops: Change[]) {
  const storage = memoryStorage();
  const first = createOfflineQueue<Change>(storage, NAME);
  first.save(ops);
  const second = createOfflineQueue<Change>(storage, NAME);
  second.load();
  const names = () => ((readJson(storage, NAME) as { ops: Change[] } | null)?.ops ?? []).map((op) => op.name);
  return { storage, first, second, names };
}

describe("createOfflineQueue", () => {
  test("a tab keeps the changes of another tab in place", () => {
    const { first, second, names } = twoTabs(change("a"));
    const third = createOfflineQueue<Change>(memoryStorage(), NAME);
    expect(third.load().ops).toEqual([]);
    first.save([change("a"), change("b")]);
    second.save([change("a"), change("c")]);
    expect(names()).toEqual(["a", "b", "c"]);
  });

  test("a change of another tab stays behind the change it builds on", () => {
    const { first, second, names } = twoTabs(change("new task"));
    second.save([change("new task"), change("edit")]);
    first.save([change("new task")]);
    expect(names()).toEqual(["new task", "edit"]);
    first.save([{ ...change("new task+"), ...mergedKeys(change("new task"), change("new task+")) }, change("later")]);
    expect(names()).toEqual(["new task+", "edit", "later"]);
  });

  test("a change that another tab sent is not stored again", () => {
    const { first, second, names } = twoTabs(change("a"));
    first.save([]);
    second.save([change("a"), change("b")]);
    expect(names()).toEqual(["b"]);
    expect(second.isSentElsewhere(change("a"))).toBe(true);
    expect(second.isSentElsewhere(change("b"))).toBe(false);
  });

  test("the tab that made a change sees that a later tab sent it", () => {
    const { first, second, names } = twoTabs(change("a"));
    second.save([]);
    expect(first.isSentElsewhere(change("a"))).toBe(true);
    first.save([change("a"), change("b")]);
    expect(names()).toEqual(["b"]);
  });

  test("a change that another tab merged with its own is still to be sent, but not stored next to it", () => {
    const { first, second, names } = twoTabs(change("a"));
    second.save([{ ...change("a+"), ...mergedKeys(change("a"), change("a+")) }]);
    expect(first.isSentElsewhere(change("a"))).toBe(false);
    first.save([change("a"), change("b")]);
    expect(names()).toEqual(["a+", "b"]);
    second.save([]);
    expect(first.isSentElsewhere(change("a"))).toBe(true);
  });

  test("a change that did not fit in the storage is still to be sent", () => {
    const queue = createOfflineQueue<Change>(
      { ...memoryStorage(), set: () => { throw new Error("full"); } },
      NAME,
    );
    queue.save([change("a")]);
    expect(queue.isSentElsewhere(change("a"))).toBe(false);
  });
});
