import { describe, expect, test } from "bun:test";
import { makeItem, toMap } from "./test-items";
import { entriesForPerson, meetingsForPerson, normalizeUrl, spaceRows, splitListItems } from "./spaces-helpers";

const person = (name: string, contexts: ("college" | "zzp")[] = [], meta = {}) =>
  makeItem("person", { name, howKnown: "", birthday: null, contact: "", notes: "", contexts }, meta);
const listItem = (text: string, listId: string, doneAt: number | null = null, meta = {}) =>
  makeItem("listItem", { text, listId, attachment: null, forWhom: null, projectId: null, doneAt, sourceEntryId: null }, meta);

describe("spaceRows", () => {
  test("sorts by name and hides trashed items", () => {
    const rows = spaceRows(
      toMap([person("Zoe"), person("Anna"), person("Gone", [], { deletedAt: 5 })]).values(),
      "person",
      null,
    );
    expect(rows.map((r) => r.name)).toEqual(["Anna", "Zoe"]);
  });

  test("filters people by their contexts and others by item context", () => {
    const items = [
      person("A", ["zzp"]),
      person("B", ["college", "zzp"]),
      person("C"),
      makeItem("topic", { name: "T" }, { context: "zzp" }),
    ];
    expect(spaceRows(items, "person", "zzp").map((r) => r.name)).toEqual(["A", "B"]);
    expect(spaceRows(items, "person", "college").map((r) => r.name)).toEqual(["B"]);
    expect(spaceRows(items, "topic", "zzp")).toHaveLength(1);
    expect(spaceRows(items, "topic", "college")).toHaveLength(0);
  });
});

describe("person relations", () => {
  test("finds entries by home and meetings by attendee", () => {
    const p = person("P");
    const mine = makeItem("entry", { text: "x", attachments: [], home: { type: "person", id: p.id }, topics: [], pinned: false, journal: false });
    const other = makeItem("entry", { text: "y", attachments: [], home: { type: "project", id: p.id }, topics: [], pinned: false, journal: false });
    const meeting = makeItem("meeting", { title: "m", startsAt: null, kind: "normal", projectId: null, personIds: [p.id], preparation: "", summary: "", followUps: "" });
    const items = [p, mine, other, meeting];
    expect(entriesForPerson(items, p.id)).toEqual([mine]);
    expect(meetingsForPerson(items, p.id)).toEqual([meeting]);
  });
});

describe("splitListItems", () => {
  test("splits open and done for one list", () => {
    const a = listItem("a", "L1");
    const b = listItem("b", "L1", 10);
    const c = listItem("c", "L2");
    const { open, done } = splitListItems([a, b, c], "L1");
    expect(open).toEqual([a]);
    expect(done).toEqual([b]);
  });
});

describe("normalizeUrl", () => {
  test("adds a scheme and rejects empty or invalid input", () => {
    expect(normalizeUrl("example.com/x")).toBe("https://example.com/x");
    expect(normalizeUrl("  ")).toBeNull();
    expect(normalizeUrl("http://")).toBeNull();
  });
});
