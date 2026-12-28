import {
  DASHBOARD_TILE_SIZES,
  type DashboardLayout,
  type DashboardMoneyModule,
  type DashboardTileSize,
} from "@backend/shared/dashboard";
import type { ModuleId } from "@/lib/modules";

/** "compact" is a contracted tile: only its header, in the rows below the open tiles. */
export type TileSize = "compact" | DashboardTileSize;

export interface PlacedTile {
  id: ModuleId;
  size: TileSize;
  /** Sizes the user can step to from here, if any. */
  smaller?: TileSize;
  larger?: TileSize;
  /** Extra span on the four-column grid, given to the last tiles so the grid ends in a straight line. */
  desktopColumns?: 2 | 4;
  desktopRows?: 2 | 3;
}

export interface TileArrangement {
  tiles: PlacedTile[];
  /** Rows of open tiles on the two- and the four-column grid; contracted tiles come below them. */
  mobileRows: number;
  desktopRows: number;
}

/** How much a money tile shows: everything, its chart without any figure, or only its header. */
export type Visibility = "all" | "chart" | "none";

const STEPS: TileSize[] = ["compact", ...DASHBOARD_TILE_SIZES];

/** Modules whose tile gains most from extra width, best first. */
const WIDE_FIRST: ModuleId[] = [
  "finance",
  "movies",
  "photos",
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

/** Default size per module, for the modules a user may open in their default order. */
export function defaultSizes(ids: ModuleId[]): Map<ModuleId, DashboardTileSize> {
  if (ids.length <= 2) return new Map(ids.map((id) => [id, "large"]));
  const [first, ...rest] = ids;
  const wideCount = rest.length - smallPairs(rest.length) * 2;
  const wide = new Set([...rest].sort((a, b) => WIDE_FIRST.indexOf(a) - WIDE_FIRST.indexOf(b)).slice(0, wideCount));
  return new Map([[first, "large"], ...rest.map((id) => [id, wide.has(id) ? "wide" : "small"] as const)]);
}

/**
 * Orders and sizes the tiles as the user left them, without holes on the two-column (phone, tablet) and
 * the four-column (desktop) grid. Small tiles are paired, so every block is two columns wide: a phone
 * stacks them, a desktop has two stacks. Whatever sticks out at the end is evened out by growing a tile.
 */
export function arrangeTiles(ids: ModuleId[], layout: DashboardLayout): TileArrangement {
  const saved = layout.order.filter((id) => ids.includes(id));
  const order = [...saved, ...ids.filter((id) => !saved.includes(id))];
  const defaults = defaultSizes(ids);
  const chosen = (id: ModuleId) => layout.sizes[id] ?? defaults.get(id)!;
  const isOpen = (id: ModuleId) => !layout.collapsed.includes(id);

  const waiting = order.filter(isOpen);
  const stacks: { blocks: PlacedTile[][]; height: number }[] = [{ blocks: [], height: 0 }, { blocks: [], height: 0 }];
  const tiles: PlacedTile[] = [];
  let mobileRows = 0;
  while (waiting.length > 0) {
    const id = waiting.shift()!;
    const size = chosen(id);
    const partner = size === "small" ? waiting.findIndex((other) => chosen(other) === "small") : -1;
    const block: PlacedTile[] =
      partner >= 0
        ? [id, waiting.splice(partner, 1)[0]].map((small) => openTile(small, "small", "small"))
        : [openTile(id, size, size === "small" ? "wide" : size)];
    const height = size === "large" ? 2 : 1;
    const [left, right] = stacks;
    const stack = right.height < left.height ? right : left;
    stack.blocks.push(block);
    stack.height += height;
    mobileRows += height;
    tiles.push(...block);
  }

  const [short, tall] = stacks[0].height <= stacks[1].height ? stacks : [stacks[1], stacks[0]];
  const gap = tall.height - short.height;
  const lastBlock = tall.blocks.at(-1);
  if (gap > 0 && lastBlock) {
    const lastHeight = lastBlock[0].size === "large" ? 2 : 1;
    if (lastHeight === gap) {
      for (const tile of lastBlock) tile.desktopColumns = lastBlock.length === 1 ? 4 : 2;
    } else {
      const block = short.blocks.at(-1)!;
      for (const tile of block) tile.desktopRows = tile.size === "large" ? 3 : 2;
    }
  }

  for (const id of order) if (!isOpen(id)) tiles.push({ id, size: "compact", larger: chosen(id) });
  return { tiles, mobileRows, desktopRows: tall.height };
}

/** A single small tile is shown wide to fill its row, so growing it starts from what is on screen. */
function openTile(id: ModuleId, chosen: DashboardTileSize, size: DashboardTileSize): PlacedTile {
  return { id, size, smaller: STEPS[STEPS.indexOf(chosen) - 1], larger: STEPS[STEPS.indexOf(size) + 1] };
}

export function resizeTile(layout: DashboardLayout, id: ModuleId, size: TileSize): DashboardLayout {
  const collapsed = layout.collapsed.filter((other) => other !== id);
  if (size === "compact") return { ...layout, collapsed: [...collapsed, id] };
  return { ...layout, collapsed, sizes: { ...layout.sizes, [id]: size } };
}

/** Opens a contracted tile at the size it had. */
export function reopenTile(layout: DashboardLayout, id: ModuleId): DashboardLayout {
  return { ...layout, collapsed: layout.collapsed.filter((other) => other !== id) };
}

/** Moves a tile to the place of another one in the shown order. */
export function moveTile(layout: DashboardLayout, tiles: PlacedTile[], id: ModuleId, target: ModuleId): DashboardLayout {
  const order = tiles.map((tile) => tile.id);
  const to = order.indexOf(target);
  order.splice(order.indexOf(id), 1);
  order.splice(to, 0, id);
  return { ...layout, order: [...order, ...layout.order.filter((other) => !order.includes(other))] };
}

/** The tile a keyboard move swaps with; open and contracted tiles each keep to their own part of the grid. */
export function neighbour(tiles: PlacedTile[], id: ModuleId, step: -1 | 1): ModuleId | undefined {
  const compact = (tile: PlacedTile) => tile.size === "compact";
  const index = tiles.findIndex((tile) => tile.id === id);
  const next = tiles[index + step];
  return next && compact(next) === compact(tiles[index]) ? next.id : undefined;
}

export function visibilityOf(layout: DashboardLayout, id: DashboardMoneyModule): Visibility {
  if (layout.collapsed.includes(id)) return "none";
  return layout.chartOnly.includes(id) ? "chart" : "all";
}

export function setVisibility(layout: DashboardLayout, id: DashboardMoneyModule, visibility: Visibility): DashboardLayout {
  if (visibility === "none") return resizeTile(layout, id, "compact");
  const chartOnly = layout.chartOnly.filter((other) => other !== id);
  return { ...reopenTile(layout, id), chartOnly: visibility === "chart" ? [...chartOnly, id] : chartOnly };
}

/** Back to the default order and sizes. What the money tiles show stays, so no amount turns up unasked. */
export function resetTiles(layout: DashboardLayout): DashboardLayout {
  const keep = layout.collapsed.filter((id) => id === "finance" || id === "cashflow");
  return { order: [], sizes: {}, collapsed: keep, chartOnly: layout.chartOnly };
}
