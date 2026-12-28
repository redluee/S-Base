import { describe, expect, it } from "bun:test";
import { DASHBOARD_TILE_SIZES, type DashboardLayout, EMPTY_DASHBOARD_LAYOUT } from "@backend/shared/dashboard";
import { MODULES, type ModuleId } from "@/lib/modules";
import {
  arrangeTiles,
  moveTile,
  neighbour,
  type PlacedTile,
  reopenTile,
  resetTiles,
  resizeTile,
  setVisibility,
  visibilityOf,
} from "./tile-layout";

const IDS = MODULES.map((module) => module.id);

function span(tile: PlacedTile, columns: number): [number, number] {
  const width = tile.size === "small" ? 1 : 2;
  const height = tile.size === "large" ? 2 : 1;
  return columns === 4 ? [tile.desktopColumns ?? width, tile.desktopRows ?? height] : [width, height];
}

/** Places the open tiles the way CSS grid's dense auto-flow does and returns whether they fill exactly `rows` rows. */
function fills(tiles: PlacedTile[], columns: number, rows: number): boolean {
  const filled = new Set<number>();
  for (const tile of tiles) {
    const [width, height] = span(tile, columns);
    const cells = (start: number) =>
      Array.from({ length: width * height }, (_, i) => start + Math.floor(i / width) * columns + (i % width));
    let start = 0;
    while ((start % columns) + width > columns || cells(start).some((cell) => filled.has(cell))) start += 1;
    for (const cell of cells(start)) filled.add(cell);
  }
  return filled.size === rows * columns && Math.max(-1, ...filled) === rows * columns - 1;
}

function check(ids: ModuleId[], layout: DashboardLayout) {
  const { tiles, mobileRows, desktopRows } = arrangeTiles(ids, layout);
  const open = tiles.filter((tile) => tile.size !== "compact");
  const complete = tiles.length === ids.length && new Set(tiles.map((tile) => tile.id)).size === ids.length;
  if (!complete || !fills(open, 2, mobileRows) || !fills(open, 4, desktopRows)) {
    throw new Error(`Bad layout for ${ids.join(", ")}: ${JSON.stringify(layout)}`);
  }
}

/** Small deterministic generator, so a failure can be repeated. */
function random(seed: number) {
  let state = seed;
  return (limit: number) => {
    state = (state * 1103515245 + 12345) % 2147483648;
    return Math.floor((state / 2147483648) * limit);
  };
}

describe("arrangeTiles", () => {
  it("leaves no holes by default for any combination of permissions", () => {
    for (let mask = 0; mask < 2 ** IDS.length; mask++) {
      check(IDS.filter((_, index) => mask & (1 << index)), EMPTY_DASHBOARD_LAYOUT);
    }
  });

  it("leaves no holes for any order, size and contraction a user can choose", () => {
    const pick = random(7);
    for (let run = 0; run < 20_000; run++) {
      const ids = IDS.filter(() => pick(4) > 0);
      const order = [...ids];
      for (let i = order.length - 1; i > 0; i--) {
        const j = pick(i + 1);
        [order[i], order[j]] = [order[j], order[i]];
      }
      const sizes = Object.fromEntries(ids.map((id) => [id, DASHBOARD_TILE_SIZES[pick(3)]]));
      check(ids, { order, sizes, collapsed: ids.filter(() => pick(5) === 0), chartOnly: [] });
    }
  });

  it("makes the first module large and widens the ones with most to show", () => {
    const { tiles } = arrangeTiles(IDS, EMPTY_DASHBOARD_LAYOUT);
    expect(tiles[0]).toMatchObject({ id: "todo", size: "large" });
    expect(tiles.filter((tile) => tile.size === "wide").map((tile) => tile.id)).toEqual(["finance", "workout", "lists", "movies"]);
  });

  it("follows the saved order, adds new modules at the end and ignores modules without access", () => {
    const layout = { ...EMPTY_DASHBOARD_LAYOUT, order: ["movies", "pulse", "finance"] satisfies ModuleId[] };
    const sized = { ...layout, sizes: { movies: "wide", finance: "wide", todo: "wide" } } satisfies DashboardLayout;
    expect(arrangeTiles(["todo", "finance", "movies"], sized).tiles.map((tile) => tile.id)).toEqual(["movies", "finance", "todo"]);
  });
});

describe("changing the layout", () => {
  const tileOf = (layout: DashboardLayout, id: ModuleId) => arrangeTiles(IDS, layout).tiles.find((tile) => tile.id === id)!;

  it("steps from large to contracted and opens again at the last size", () => {
    let layout = resizeTile(EMPTY_DASHBOARD_LAYOUT, "finance", "large");
    expect(tileOf(layout, "finance").larger).toBeUndefined();
    layout = resizeTile(layout, "finance", tileOf(layout, "finance").smaller!);
    expect(tileOf(layout, "finance").size).toBe("wide");
    layout = resizeTile(layout, "finance", "compact");
    expect(tileOf(layout, "finance")).toEqual({ id: "finance", size: "compact", larger: "wide" });
    expect(tileOf(reopenTile(layout, "finance"), "finance").size).toBe("wide");
  });

  it("moves a tile to the place of another and keeps modules without access", () => {
    const layout: DashboardLayout = { ...EMPTY_DASHBOARD_LAYOUT, order: ["todo", "pulse", "finance", "movies"] };
    const { tiles } = arrangeTiles(["todo", "finance", "movies"], { ...layout, sizes: { todo: "wide", finance: "wide", movies: "wide" } });
    expect(moveTile(layout, tiles, "todo", "movies").order).toEqual(["finance", "movies", "todo", "pulse"]);
    expect(moveTile(layout, tiles, "movies", "todo").order).toEqual(["movies", "todo", "finance", "pulse"]);
  });

  it("keeps keyboard moves among open or among contracted tiles", () => {
    const { tiles } = arrangeTiles(["todo", "finance", "movies"], { ...EMPTY_DASHBOARD_LAYOUT, collapsed: ["movies"] });
    expect(neighbour(tiles, "todo", 1)).toBe("finance");
    expect(neighbour(tiles, "todo", -1)).toBeUndefined();
    expect(neighbour(tiles, "finance", 1)).toBeUndefined();
  });

  it("steps a money tile through everything, chart only and nothing", () => {
    const chart = setVisibility(EMPTY_DASHBOARD_LAYOUT, "finance", "chart");
    expect([visibilityOf(chart, "finance"), visibilityOf(chart, "cashflow")]).toEqual(["chart", "all"]);
    const none = setVisibility(chart, "finance", "none");
    expect(visibilityOf(none, "finance")).toBe("none");
    expect(tileOf(none, "finance").size).toBe("compact");
    expect(visibilityOf(reopenTile(none, "finance"), "finance")).toBe("chart");
    expect(setVisibility(none, "finance", "all")).toEqual(EMPTY_DASHBOARD_LAYOUT);
  });

  it("never reveals amounts on a reset", () => {
    const layout: DashboardLayout = { order: ["you"], sizes: { you: "large" }, collapsed: ["cashflow", "todo"], chartOnly: ["finance"] };
    expect(resetTiles(layout)).toEqual({ order: [], sizes: {}, collapsed: ["cashflow"], chartOnly: ["finance"] });
  });
});
