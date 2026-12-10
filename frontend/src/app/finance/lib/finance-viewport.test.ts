import { describe, expect, it } from "bun:test";
import { bottomGap } from "./finance-viewport";

describe("bottomGap", () => {
  it("is 0 when the visible viewport fills the layout viewport", () => {
    expect(bottomGap(800, 800, 0, 1)).toBe(0);
  });
  it("lifts by the part of the layout viewport hidden behind a toolbar", () => {
    expect(bottomGap(800, 744, 0, 1)).toBe(56);
    expect(bottomGap(800, 743.6, 0, 1)).toBe(56);
  });
  it("ignores the on-screen keyboard, pinch zoom and negative gaps", () => {
    expect(bottomGap(800, 450, 0, 1)).toBe(0);
    expect(bottomGap(800, 400, 100, 2)).toBe(0);
    expect(bottomGap(800, 820, 0, 1)).toBe(0);
  });
});
