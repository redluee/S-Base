import { describe, expect, test } from "bun:test";
import { toggleSelection } from "./selection-range";

const order = ["a", "b", "c", "d"];

describe("toggleSelection", () => {
  test("toggles a single item", () => {
    expect([...toggleSelection(new Set(), "b")]).toEqual(["b"]);
    expect([...toggleSelection(new Set(["b"]), "b")]).toEqual([]);
  });

  test("selects a range in either direction", () => {
    expect([...toggleSelection(new Set(["c"]), "a", { anchor: "c", order })].sort()).toEqual(["a", "b", "c"]);
  });

  test("falls back to a toggle when the anchor is elsewhere", () => {
    expect([...toggleSelection(new Set(["x"]), "a", { anchor: "x", order })].sort()).toEqual(["a", "x"]);
  });
});
