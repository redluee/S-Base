/** Appends the items of a new page, skipping any whose key is already shown. */
export function appendUnique<T>(existing: T[], incoming: T[], keyOf: (item: T) => string): T[] {
  const seen = new Set(existing.map(keyOf));
  const added: T[] = [];
  for (const item of incoming) {
    const key = keyOf(item);
    if (seen.has(key)) continue;
    seen.add(key);
    added.push(item);
  }
  return added.length === 0 ? existing : [...existing, ...added];
}

export interface PagingState {
  hasMore: boolean;
  loading: boolean;
  error: string;
}

/** Automatic loading only runs while more pages exist, nothing is in flight and the last attempt did not fail. */
export function canLoadMore(state: PagingState): boolean {
  return state.hasMore && !state.loading && !state.error;
}

/** Row index for the enter animation delay: restarts with every page so appended rows do not wait long. */
export function staggerIndex(index: number, pageSize: number, max = 10): number {
  return Math.min(pageSize > 0 ? index % pageSize : index, max);
}
