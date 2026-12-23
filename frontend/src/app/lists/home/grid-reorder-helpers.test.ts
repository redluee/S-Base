import { describe, expect, it } from "bun:test";
import { moveByStep, moveOnto, targetAt } from "./grid-reorder-helpers";

const rects = [
  { id: "a", left: 0, top: 0, width: 100, height: 100 },
  { id: "b", left: 110, top: 0, width: 100, height: 150 },
  { id: "c", left: 0, top: 110, width: 100, height: 100 },
];

describe("targetAt", () => {
  it("finds the tile under the pointer, ignoring the dragged one", () => {
    expect(targetAt(rects, "a", 150, 50)).toBe("b");
    expect(targetAt(rects, "b", 50, 50)).toBe("a");
    expect(targetAt(rects, "a", 50, 50)).toBeNull();
  });

  it("snaps to a nearby tile across a gap but not far away", () => {
    expect(targetAt(rects, "a", 105, 160)).toBe("c");
    expect(targetAt(rects, "a", 600, 600)).toBeNull();
  });
});

describe("moves", () => {
  const ids = ["a", "b", "c"];
  it("goes after the target when moving forward and before it when moving back", () => {
    expect(moveOnto(ids, "a", "c")).toEqual({ afterId: "c", beforeId: null });
    expect(moveOnto(ids, "c", "a")).toEqual({ afterId: null, beforeId: "a" });
    expect(moveOnto(ids, "a", "a")).toBeNull();
  });

  it("steps by keyboard and stops at the ends", () => {
    expect(moveByStep(ids, "b", 1)).toEqual({ afterId: "c", beforeId: null });
    expect(moveByStep(ids, "a", -1)).toBeNull();
  });
});
