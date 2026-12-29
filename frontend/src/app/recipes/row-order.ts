export function moveRow<T>(rows: T[], from: number, to: number): T[] {
  if (from === to || !(from in rows) || to < 0 || to >= rows.length) return rows;
  const next = [...rows];
  const [moved] = next.splice(from, 1);
  next.splice(to, 0, moved);
  return next;
}

/** The place a dragged row gets when it is dropped at `y`: after every other row whose middle it has passed. */
export function dropIndex(middles: number[], from: number, y: number): number {
  return middles.filter((middle, i) => i !== from && y >= middle).length;
}

/** How far each row has to shift to show what the list looks like after the drop. */
export function rowShifts(heights: number[], gap: number, from: number, to: number): number[] {
  const step = heights[from] + gap;
  return heights.map((_, i) => {
    if (i === from) {
      const passed = to > from ? heights.slice(from + 1, to + 1) : heights.slice(to, from);
      const distance = passed.reduce((sum, height) => sum + height + gap, 0);
      return to > from ? distance : -distance;
    }
    if (i < from && to <= i) return step;
    if (i > from && to >= i) return -step;
    return 0;
  });
}
