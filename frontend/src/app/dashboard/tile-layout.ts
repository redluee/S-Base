import type { ModuleId } from "@/lib/modules";

export type TileSize = "full" | "hero" | "wide" | "small";

export interface PlacedTile {
  id: ModuleId;
  size: TileSize;
}

/** Modules whose tile gains most from extra width, best first. */
const WIDE_FIRST: ModuleId[] = [
  "finance",
  "movies",
  "workout",
  "lists",
  "cashflow",
  "minecraft",
  "pulse",
  "minor",
  "recipes",
  "resume",
  "todo",
  "lyric_quotes",
  "you",
];

/**
 * How many pairs of small tiles go with `rest` tiles next to the hero. A wide tile and a pair of small
 * tiles are both two columns, so an even number of those slots always closes every four-column row.
 */
export function smallPairs(rest: number): number {
  const minimumWide = rest >= 6 ? 2 : rest > 0 ? 1 : 0;
  for (let pairs = Math.floor(rest / 2); pairs >= 0; pairs--) {
    if ((rest - pairs) % 2 === 0 && rest - pairs * 2 >= minimumWide) return pairs;
  }
  return 0;
}

/**
 * Sizes and orders the tiles so the bento grid has no holes for any set of modules, on both the
 * two-column (phone, tablet) and the four-column (desktop) grid. Keeps the given order where it can.
 */
export function layoutTiles(ids: ModuleId[]): PlacedTile[] {
  if (ids.length === 0) return [];
  if (ids.length === 1) return [{ id: ids[0], size: "full" }];
  if (ids.length === 2) return ids.map((id) => ({ id, size: "hero" }));

  const [hero, ...rest] = ids;
  const wideCount = rest.length - smallPairs(rest.length) * 2;
  const wide = new Set(
    [...rest].sort((a, b) => WIDE_FIRST.indexOf(a) - WIDE_FIRST.indexOf(b)).slice(0, wideCount),
  );
  const small = rest.filter((id) => !wide.has(id));
  const tiles: PlacedTile[] = [{ id: hero, size: "hero" }];
  for (const id of rest) {
    if (wide.has(id)) tiles.push({ id, size: "wide" });
    else if (small[0] === id) tiles.push(...small.splice(0, 2).map((pair) => ({ id: pair, size: "small" as const })));
  }
  return tiles;
}
