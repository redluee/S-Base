import { positionAfter, positionBefore, positionBetween, rebalancedPositions } from "@backend/shared/todo";
import type { Move } from "@/components/motion/reorder-helpers";

export interface Positioned {
  id: string;
  position: number;
}

export interface PositionUpdate {
  id: string;
  position: number;
}

export const byPosition = (a: { position: number; id: string }, b: { position: number; id: string }): number =>
  a.position - b.position || a.id.localeCompare(b.id);

export function edgePosition(siblings: Positioned[], at: "start" | "end" = "end"): number {
  if (siblings.length === 0) return 0;
  const sorted = [...siblings].sort(byPosition);
  return at === "start" ? positionBefore(sorted[0].position) : positionAfter(sorted[sorted.length - 1].position);
}

export function planMove(siblings: Positioned[], id: string, move: Move<string>): PositionUpdate[] | null {
  const ordered = [...siblings].sort(byPosition);
  const moved = ordered.find((row) => row.id === id);
  if (!moved) return null;
  const rest = ordered.filter((row) => row.id !== id);
  const anchor = move.afterId ?? move.beforeId;
  const anchorAt = anchor === null ? -1 : rest.findIndex((row) => row.id === anchor);
  if (anchor !== null && anchorAt === -1) return null;
  const at = anchor === null ? 0 : anchorAt + (move.afterId !== null ? 1 : 0);
  const next = [...rest.slice(0, at), moved, ...rest.slice(at)];
  if (next.every((row, i) => row.id === ordered[i].id)) return null;
  const position = positionBetween(rest[at - 1]?.position, rest[at]?.position);
  if (position !== null) return [{ id, position }];
  return rebalancedPositions(next.length).flatMap((value, i) =>
    next[i].position === value ? [] : [{ id: next[i].id, position: value }],
  );
}
