import { describe, expect, test } from "bun:test";
import { countUpValue } from "./count-up";

describe("countUpValue", () => {
  test("starts at the old value and ends at the exact new value", () => {
    expect(countUpValue(400, 812.5, 0)).toBe(400);
    expect(countUpValue(400, 812.5, 1)).toBe(812.5);
  });

  test("eases out and counts in whole numbers", () => {
    expect(countUpValue(0, 1000, 0.5)).toBe(875);
  });

  test("counts down when a set is unchecked", () => {
    expect(countUpValue(1000, 0, 0.5)).toBe(125);
  });

  test("clamps progress before the first frame", () => {
    expect(countUpValue(100, 200, -0.1)).toBe(100);
  });
});
