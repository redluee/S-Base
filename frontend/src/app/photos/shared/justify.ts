export interface Sized {
  id: string;
  width: number;
  height: number;
}

export interface Tile<T> {
  item: T;
  width: number;
}

export interface Row<T> {
  key: string;
  height: number;
  tiles: Tile<T>[];
}

export const GRID_GAP = 4;

export function ratioOf(item: Sized): number {
  if (!item.width || !item.height) return 4 / 3;
  return Math.min(3, Math.max(0.5, item.width / item.height));
}

export function targetRowHeight(width: number): number {
  return width < 600 ? 118 : Math.round(Math.min(180, Math.max(130, width * 0.14)));
}

export function justify<T extends Sized>(items: T[], width: number, target: number, gap = GRID_GAP): Row<T>[] {
  if (width <= 0) return [];
  const rows: Row<T>[] = [];
  let pending: T[] = [];
  let ratios = 0;
  const push = (height: number) => {
    const tiles = pending.map((item) => ({ item, width: Math.floor(ratioOf(item) * height * 100) / 100 }));
    rows.push({ key: pending[0].id, height: Math.round(height), tiles });
    pending = [];
    ratios = 0;
  };
  const heightFor = () => (width - gap * (pending.length - 1)) / ratios;
  for (const item of items) {
    pending.push(item);
    ratios += ratioOf(item);
    if (heightFor() <= target) push(heightFor());
  }
  if (pending.length > 0) push(Math.min(target, heightFor()));
  return rows;
}

export function chunkRows<T>(rows: Row<T>[], size: number, gap = GRID_GAP) {
  const chunks: { key: string; height: number; rows: Row<T>[] }[] = [];
  for (let start = 0; start < rows.length; start += size) {
    const part = rows.slice(start, start + size);
    const height = part.reduce((sum, row) => sum + row.height, 0) + gap * (part.length - 1);
    chunks.push({ key: part[0].key, height, rows: part });
  }
  return chunks;
}
