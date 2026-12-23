import { describe, expect, it } from "bun:test";
import { edgePosition, planMove } from "./positions";

const rows = [
  { id: "a", position: 0 },
  { id: "b", position: 1 },
  { id: "c", position: 2 },
];

describe("edgePosition", () => {
  it("appends and prepends", () => {
    expect(edgePosition([])).toBe(0);
    expect(edgePosition(rows)).toBe(3);
    expect(edgePosition(rows, "start")).toBe(-1);
  });
});

describe("planMove", () => {
  it("places between neighbours with a fractional position", () => {
    expect(planMove(rows, "c", { afterId: "a", beforeId: null })).toEqual([{ id: "c", position: 0.5 }]);
  });

  it("moves to the start and the end", () => {
    expect(planMove(rows, "c", { afterId: null, beforeId: "a" })).toEqual([{ id: "c", position: -1 }]);
    expect(planMove(rows, "a", { afterId: "c", beforeId: null })).toEqual([{ id: "a", position: 3 }]);
  });

  it("returns null when nothing changes or the anchor is unknown", () => {
    expect(planMove(rows, "b", { afterId: "a", beforeId: null })).toBeNull();
    expect(planMove(rows, "b", { afterId: "zzz", beforeId: null })).toBeNull();
    expect(planMove(rows, "nope", { afterId: "a", beforeId: null })).toBeNull();
  });

  it("rebalances every sibling when the gap is used up", () => {
    const tight = [
      { id: "a", position: 1 },
      { id: "b", position: 1 + 1e-10 },
      { id: "c", position: 5 },
    ];
    const plan = planMove(tight, "c", { afterId: "a", beforeId: null });
    expect(plan).toEqual([
      { id: "a", position: 0 },
      { id: "c", position: 1 },
      { id: "b", position: 2 },
    ]);
  });
});
