export const DASHBOARD_MODULES = [
  "todo",
  "finance",
  "workout",
  "lists",
  "photos",
  "movies",
  "cashflow",
  "recipes",
  "minor",
  "minecraft",
  "resume",
  "pulse",
  "lyric_quotes",
  "you",
] as const;
export type DashboardModule = (typeof DASHBOARD_MODULES)[number];

export const DASHBOARD_TILE_SIZES = ["small", "wide", "large"] as const;
export type DashboardTileSize = (typeof DASHBOARD_TILE_SIZES)[number];

export const DASHBOARD_MONEY_MODULES = ["finance", "cashflow"] as const;
export type DashboardMoneyModule = (typeof DASHBOARD_MONEY_MODULES)[number];

export interface DashboardLayout {
  order: DashboardModule[];
  sizes: Partial<Record<DashboardModule, DashboardTileSize>>;
  collapsed: DashboardModule[];
  chartOnly: DashboardMoneyModule[];
}

export const EMPTY_DASHBOARD_LAYOUT: DashboardLayout = { order: [], sizes: {}, collapsed: [], chartOnly: [] };
