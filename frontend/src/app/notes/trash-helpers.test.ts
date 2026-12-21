import { describe, expect, test } from "bun:test";
import { TRASH_DAYS } from "@backend/shared/notes";
import { archivedGroups, daysLeft, trashedItems } from "./trash-helpers";
import { makeItem } from "./test-items";

const page = (title: string, meta = {}) => makeItem("page", { title, body: "", projectId: null, topics: [] }, meta);
const topic = (name: string, meta = {}) => makeItem("topic", { name }, meta);

describe("archivedGroups", () => {
  test("groups archived items by type and skips trashed and active ones", () => {
    const groups = archivedGroups([
      topic("T", { archivedAt: 3 }),
      page("Oud", { archivedAt: 1 }),
      page("Nieuw", { archivedAt: 2 }),
      page("Actief"),
      page("Weg", { archivedAt: 1, deletedAt: 2 }),
    ]);
    expect(groups.map((g) => g.type)).toEqual(["page", "topic"]);
    expect(groups[0]?.items.map((i) => (i.type === "page" ? i.data.title : ""))).toEqual(["Nieuw", "Oud"]);
  });
});

describe("trash", () => {
  test("lists deleted items newest first", () => {
    const items = trashedItems([page("A", { deletedAt: 1 }), page("B"), page("C", { deletedAt: 5 })]);
    expect(items.map((i) => (i.type === "page" ? i.data.title : ""))).toEqual(["C", "A"]);
  });

  test("counts the days left before automatic purge", () => {
    const day = 86_400_000;
    expect(daysLeft({ deletedAt: 0 }, 0)).toBe(TRASH_DAYS);
    expect(daysLeft({ deletedAt: 0 }, day + 1)).toBe(TRASH_DAYS - 1);
    expect(daysLeft({ deletedAt: 0 }, 40 * day)).toBe(0);
  });
});
