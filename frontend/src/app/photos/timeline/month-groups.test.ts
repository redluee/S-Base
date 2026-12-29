import { describe, expect, test } from "bun:test";
import { groupBy } from "./month-groups";

describe("groupBy", () => {
  test("keeps the order of first appearance", () => {
    expect(groupBy(["b1", "b2", "a1", "b3"], (value) => value[0])).toEqual([
      { key: "b", items: ["b1", "b2", "b3"] },
      { key: "a", items: ["a1"] },
    ]);
  });
});
