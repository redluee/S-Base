import { describe, expect, it } from "bun:test";
import { selectRange, subtasksToText, toggleSelected } from "./subtask-selection";

describe("subtasksToText", () => {
  it("puts every subtask on its own line, in order", () => {
    expect(
      subtasksToText([
        { id: 2, title: "Melk" },
        { id: 1, title: " Brood " },
        { id: 3, title: " " },
      ]),
    ).toBe("Melk\nBrood");
  });
});

describe("toggleSelected", () => {
  it("adds and removes without changing the original", () => {
    const original = new Set([1]);
    expect([...toggleSelected(original, 2)]).toEqual([1, 2]);
    expect([...toggleSelected(original, 1)]).toEqual([]);
    expect([...original]).toEqual([1]);
  });
});

describe("selectRange", () => {
  const ids = [5, 3, 9, 7];

  it("selects everything between the anchor and the target in both directions", () => {
    expect([...selectRange(ids, new Set([3]), 3, 7)].sort()).toEqual([3, 7, 9]);
    expect([...selectRange(ids, new Set([9]), 9, 5)].sort()).toEqual([3, 5, 9]);
  });

  it("toggles the target when the anchor is missing", () => {
    expect([...selectRange(ids, new Set(), null, 9)]).toEqual([9]);
    expect([...selectRange(ids, new Set([9]), 42, 9)]).toEqual([]);
  });
});
