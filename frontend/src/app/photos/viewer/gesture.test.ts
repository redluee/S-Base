import { describe, expect, test } from "bun:test";
import { clampZoom, classifySwipe, NO_ZOOM, zoomAt } from "./gesture";

describe("viewer gestures", () => {
  test("classifies swipes", () => {
    expect(classifySwipe(-120, 10)).toBe("next");
    expect(classifySwipe(120, 10)).toBe("previous");
    expect(classifySwipe(5, 180)).toBe("close");
    expect(classifySwipe(5, -180)).toBeNull();
    expect(classifySwipe(30, 20)).toBeNull();
  });

  test("clamps zoom and pan", () => {
    expect(clampZoom({ scale: 0.5, x: 40, y: 40 }, 100, 100)).toEqual(NO_ZOOM);
    expect(clampZoom({ scale: 2, x: 400, y: -400 }, 100, 80)).toEqual({ scale: 2, x: 50, y: -40 });
  });

  test("keeps the touched point in place", () => {
    expect(zoomAt(NO_ZOOM, 2, 30, -10)).toEqual({ scale: 2, x: -30, y: 10 });
  });
});
