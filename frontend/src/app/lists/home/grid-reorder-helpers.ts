import type { Move } from "@/components/motion/reorder-helpers";

export interface TileRect {
  id: string;
  left: number;
  top: number;
  width: number;
  height: number;
}

export function targetAt(rects: TileRect[], draggedId: string, x: number, y: number): string | null {
  const others = rects.filter((rect) => rect.id !== draggedId);
  const inside = others.find((r) => x >= r.left && x <= r.left + r.width && y >= r.top && y <= r.top + r.height);
  if (inside) return inside.id;
  let best: { id: string; distance: number } | null = null;
  for (const r of others) {
    const distance = Math.hypot(x - (r.left + r.width / 2), y - (r.top + r.height / 2));
    if (distance < 80 && (!best || distance < best.distance)) best = { id: r.id, distance };
  }
  return best?.id ?? null;
}

export function moveOnto(ids: string[], draggedId: string, targetId: string): Move<string> | null {
  const from = ids.indexOf(draggedId);
  const to = ids.indexOf(targetId);
  if (from === -1 || to === -1 || from === to) return null;
  return from < to ? { afterId: targetId, beforeId: null } : { afterId: null, beforeId: targetId };
}

export function moveByStep(ids: string[], id: string, step: -1 | 1): Move<string> | null {
  const at = ids.indexOf(id);
  const neighbour = ids[at + step];
  return at === -1 || neighbour === undefined ? null : moveOnto(ids, id, neighbour);
}
