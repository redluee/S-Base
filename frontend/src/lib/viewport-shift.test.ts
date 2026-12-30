import { describe, expect, it } from "bun:test";
import { viewportShift } from "./viewport-shift";

describe("viewportShift", () => {
  it("is 0 when fixed elements sit at the bottom of the screen", () => {
    expect(viewportShift(800, { height: 800, offsetTop: 0, scale: 1 })).toBe(0);
  });
  it("measures a page that kept the height it had with the keyboard open", () => {
    expect(viewportShift(460, { height: 800, offsetTop: 0, scale: 1 })).toBe(340);
    expect(viewportShift(800, { height: 800, offsetTop: 340, scale: 1 })).toBe(340);
  });
  it("never lifts, and ignores small differences and zoom", () => {
    expect(viewportShift(800, { height: 460, offsetTop: 0, scale: 1 })).toBe(0);
    expect(viewportShift(800, { height: 744, offsetTop: 0, scale: 1 })).toBe(0);
    expect(viewportShift(744, { height: 800, offsetTop: 0, scale: 1 })).toBe(0);
    expect(viewportShift(400, { height: 400, offsetTop: 200, scale: 2 })).toBe(0);
  });
});
