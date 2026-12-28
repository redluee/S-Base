export function toggleSelection(
  current: ReadonlySet<string>,
  id: string,
  options: { anchor?: string | null; order?: string[] } = {},
): Set<string> {
  const next = new Set(current);
  const { anchor, order } = options;
  if (anchor && order) {
    const from = order.indexOf(anchor);
    const to = order.indexOf(id);
    if (from >= 0 && to >= 0) {
      for (const between of order.slice(Math.min(from, to), Math.max(from, to) + 1)) next.add(between);
      return next;
    }
  }
  if (next.has(id)) next.delete(id);
  else next.add(id);
  return next;
}
