import { describe, expect, test } from "bun:test";
import type { NotesItem } from "@backend/shared/notes";
import { makeItem } from "./test-items";
import { toggleTopic, visibleTopics } from "./topic-helpers";

describe("toggleTopic", () => {
  test("adds and removes", () => {
    expect(toggleTopic(["a"], "b")).toEqual(["a", "b"]);
    expect(toggleTopic(["a", "b"], "a")).toEqual(["b"]);
  });
});

describe("visibleTopics", () => {
  test("hides archived, deleted and unknown topics", () => {
    const live = makeItem("topic", { name: "Live" });
    const archived = makeItem("topic", { name: "Old" }, { archivedAt: 5 });
    const deleted = makeItem("topic", { name: "Gone" }, { deletedAt: 5 });
    const all = new Map<string, NotesItem>([live, archived, deleted].map((x) => [x.id, x]));
    const names = visibleTopics([live.id, archived.id, deleted.id, "missing"], (id) => all.get(id)).map((x) => x.data.name);
    expect(names).toEqual(["Live"]);
  });
});
