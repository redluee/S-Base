import { describe, expect, test } from "bun:test";
import { togglePerson, visiblePeople } from "./meeting-helpers";
import { makeItem } from "./test-items";

const person = (name: string, meta = {}) =>
  makeItem("person", { name, howKnown: "", birthday: null, contact: "", notes: "", contexts: [] }, meta);

describe("togglePerson", () => {
  test("adds and removes", () => {
    expect(togglePerson(["a"], "b")).toEqual(["a", "b"]);
    expect(togglePerson(["a", "b"], "a")).toEqual(["b"]);
  });
});

describe("visiblePeople", () => {
  test("sorts by name and hides deleted", () => {
    const list = visiblePeople([person("Zed"), person("Anna"), person("Weg", { deletedAt: 1 })]);
    expect(list.map((p) => p.data.name)).toEqual(["Anna", "Zed"]);
  });
});
