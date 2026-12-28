import { describe, expect, test } from "bun:test";
import { chunkRows, justify } from "./justify";

const items = Array.from({ length: 23 }, (_, index) => ({
  id: String(index),
  width: index % 3 === 0 ? 800 : 1200,
  height: index % 3 === 0 ? 1200 : 800,
}));

describe("justify", () => {
  test("fills every full row exactly", () => {
    const rows = justify(items, 1000, 160);
    for (const row of rows.slice(0, -1)) {
      const used = row.tiles.reduce((sum, tile) => sum + tile.width, 0) + 4 * (row.tiles.length - 1);
      expect(Math.abs(used - 1000)).toBeLessThan(1);
      expect(row.height).toBeLessThanOrEqual(160);
    }
    expect(rows.flatMap((row) => row.tiles.map((tile) => tile.item.id))).toEqual(items.map((item) => item.id));
  });

  test("does not stretch the last row", () => {
    const [row] = justify(items.slice(1, 2), 1000, 160);
    expect(row.height).toBe(160);
    expect(row.tiles[0].width).toBe(240);
  });

  test("copes with missing sizes and no width", () => {
    expect(justify([{ id: "a", width: 0, height: 0 }], 300, 100)[0].tiles[0].width).toBeCloseTo(133.33, 1);
    expect(justify(items, 0, 100)).toEqual([]);
  });

  test("chunks rows with their exact height", () => {
    const rows = justify(items, 500, 120);
    const chunks = chunkRows(rows, 2);
    expect(chunks.flatMap((chunk) => chunk.rows)).toEqual(rows);
    expect(chunks[0].height).toBe(rows[0].height + rows[1].height + 4);
  });
});
