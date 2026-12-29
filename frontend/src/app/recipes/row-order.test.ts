import { describe, expect, test } from "bun:test";
import { dropIndex, moveRow, rowShifts } from "./row-order";

describe("moveRow", () => {
  test("moves a row and ignores places outside the list", () => {
    const rows = ["a", "b", "c", "d"];
    expect(moveRow(rows, 0, 2)).toEqual(["b", "c", "a", "d"]);
    expect(moveRow(rows, 3, 0)).toEqual(["d", "a", "b", "c"]);
    for (const [from, to] of [[1, 1], [0, -1], [3, 4], [9, 0]]) expect(moveRow(rows, from, to)).toBe(rows);
  });
});

describe("dropIndex", () => {
  const middles = [20, 100, 220, 300];
  test("a row dropped just past its neighbour lands right after that neighbour", () => {
    expect(dropIndex(middles, 0, 110)).toBe(1);
    expect(dropIndex(middles, 0, 90)).toBe(0);
    expect(dropIndex(middles, 3, 210)).toBe(2);
    expect(dropIndex(middles, 3, 10)).toBe(0);
    expect(dropIndex(middles, 1, 999)).toBe(3);
  });
});

describe("rowShifts", () => {
  test("previews the new order for rows of different heights", () => {
    const heights = [40, 100, 60];
    const gap = 10;
    for (let from = 0; from < heights.length; from++) {
      for (let to = 0; to < heights.length; to++) {
        const tops = heights.map((_, i) => heights.slice(0, i).reduce((sum, h) => sum + h + gap, 0));
        const shifts = rowShifts(heights, gap, from, to);
        const order = moveRow([0, 1, 2], from, to);
        let top = 0;
        for (const row of order) {
          expect(tops[row] + shifts[row]).toBe(top);
          top += heights[row] + gap;
        }
      }
    }
  });
});
