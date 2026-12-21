import { describe, expect, test } from "bun:test";
import { movedTooFar } from "./long-press";

describe("long press", () => {
  test("small finger jitter keeps the press alive", () => {
    expect(movedTooFar({ x: 10, y: 10 }, { x: 14, y: 16 })).toBe(false);
  });

  test("moving or scrolling past the tolerance cancels it", () => {
    expect(movedTooFar({ x: 10, y: 10 }, { x: 10, y: 30 })).toBe(true);
    expect(movedTooFar({ x: 0, y: 0 }, { x: 8, y: 8 }, 10)).toBe(true);
  });
});
