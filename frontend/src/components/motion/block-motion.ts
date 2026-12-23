import type { Move } from "./reorder-helpers";

export const DISMISS_DISTANCE_PX = 96;
export const DISMISS_VELOCITY = 0.6;

export function shouldDismissDrag(dy: number, velocityY: number): boolean {
  return dy >= DISMISS_DISTANCE_PX || (dy > 24 && velocityY >= DISMISS_VELOCITY);
}

export interface DebouncedSaver<T> {
  schedule: (value: T) => void;
  flush: () => void;
  cancel: () => void;
  pending: () => boolean;
}

export function createDebouncedSaver<T>(save: (value: T) => void, delayMs: number): DebouncedSaver<T> {
  let timer: ReturnType<typeof setTimeout> | null = null;
  let value: T | undefined;
  let has = false;
  const run = () => {
    if (timer) clearTimeout(timer);
    timer = null;
    if (!has) return;
    const next = value as T;
    has = false;
    value = undefined;
    save(next);
  };
  return {
    schedule: (next) => {
      value = next;
      has = true;
      if (timer) clearTimeout(timer);
      timer = setTimeout(run, delayMs);
    },
    flush: run,
    cancel: () => {
      if (timer) clearTimeout(timer);
      timer = null;
      has = false;
      value = undefined;
    },
    pending: () => has,
  };
}

export function reorderIndex(centers: number[], pointerY: number): number {
  let index = 0;
  for (const center of centers) {
    if (pointerY > center) index += 1;
  }
  return index;
}

export function moveForReorder<Id extends string | number>(ids: Id[], from: number, to: number): Move<Id> | null {
  if (from === to || from < 0 || to < 0 || from >= ids.length || to >= ids.length) return null;
  const rest = ids.filter((_, i) => i !== from);
  return { afterId: rest[to - 1] ?? null, beforeId: rest[to] ?? null };
}

const FLIP_MIN_PX = 1;

export function flipDeltas<Id extends string | number>(before: Map<Id, number>, after: Map<Id, number>): [Id, number][] {
  const deltas: [Id, number][] = [];
  for (const [id, top] of after) {
    const from = before.get(id);
    if (from === undefined) continue;
    const delta = Math.round(from - top);
    if (Math.abs(from - top) >= FLIP_MIN_PX) deltas.push([id, delta]);
  }
  return deltas;
}

export function sameOrder<Id extends string | number>(a: readonly Id[], b: readonly Id[]): boolean {
  return a.length === b.length && a.every((id, i) => id === b[i]);
}

export function arrayMove<T>(items: T[], from: number, to: number): T[] {
  const copy = items.slice();
  const [item] = copy.splice(from, 1);
  copy.splice(to, 0, item);
  return copy;
}
