import { describe, expect, it } from "bun:test";
import { MODULES } from "@/lib/modules";
import { layoutTiles, type PlacedTile } from "./tile-layout";

const SPANS = { full: [4, 2], hero: [2, 2], wide: [2, 1], small: [1, 1] } as const;

/** Places tiles the way CSS grid's sparse auto-flow does and returns the filled cells and the row count. */
function place(tiles: PlacedTile[], columns: number) {
  const filled = new Set<string>();
  let row = 0;
  let column = 0;
  let rows = 0;
  for (const { size } of tiles) {
    const width = Math.min(SPANS[size][0], columns);
    const height = SPANS[size][1];
    const cells = () => Array.from({ length: width * height }, (_, i) => `${row + Math.floor(i / width)}:${column + (i % width)}`);
    while (column + width > columns || cells().some((cell) => filled.has(cell))) {
      column += 1;
      if (column >= columns) {
        column = 0;
        row += 1;
      }
    }
    for (const cell of cells()) filled.add(cell);
    rows = Math.max(rows, row + height);
    column += width;
  }
  return { filled: filled.size, rows };
}

describe("layoutTiles", () => {
  it("shows every module once and leaves no holes for any combination of permissions", () => {
    const ids = MODULES.map((module) => module.id);
    for (let mask = 0; mask < 2 ** ids.length; mask++) {
      const allowed = ids.filter((_, index) => mask & (1 << index));
      const tiles = layoutTiles(allowed);
      const failed = [2, 4].some((columns) => {
        const { filled, rows } = place(tiles, columns);
        return filled !== rows * columns;
      });
      const complete = tiles.length === allowed.length && new Set(tiles.map((tile) => tile.id)).size === allowed.length;
      if (failed || !complete) throw new Error(`Bad layout for ${allowed.join(", ")}`);
    }
  });

  it("makes the first module the hero and widens the ones with most to show", () => {
    const tiles = layoutTiles(MODULES.map((module) => module.id));
    expect(tiles[0]).toEqual({ id: "todo", size: "hero" });
    expect(tiles.filter((tile) => tile.size === "wide").map((tile) => tile.id)).toEqual(["finance", "workout", "lists", "movies"]);
  });
});
