import { describe, expect, it } from "bun:test";
import { visibleArea } from "./visible-area";

describe("visibleArea", () => {
  it("gives the part above the keyboard", () => {
    expect(visibleArea(800, { height: 460, offsetTop: 0, scale: 1 })).toEqual({ top: 0, height: 460 });
  });

  it("follows iOS when it moves the page up behind the keyboard", () => {
    expect(visibleArea(800, { height: 460, offsetTop: 120.4, scale: 1 })).toEqual({ top: 120, height: 460 });
  });

  it("does nothing without a keyboard or while zoomed in", () => {
    expect(visibleArea(800, { height: 800, offsetTop: 0, scale: 1 })).toBeNull();
    expect(visibleArea(800, { height: 740, offsetTop: 0, scale: 1 })).toBeNull();
    expect(visibleArea(800, { height: 400, offsetTop: 0, scale: 2 })).toBeNull();
  });
});
