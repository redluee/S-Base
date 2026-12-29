/** The filters of each list, as they were last seen in this tab. */
const queries = new Map<string, string>();

export function rememberQuery(path: string, query: string) {
  queries.set(path, query);
}

/** The address of a list with the filters it had. */
export function lastAddress(path: string): string {
  const query = queries.get(path);
  return query ? `${path}?${query}` : path;
}

interface HistoryEntries {
  currentEntry: { index: number } | null;
  entries: () => { url: string | null }[];
}

/** Whether the back button of the browser would go to this path. False where the browser can not tell. */
export function isPreviousPage(path: string): boolean {
  const { navigation } = window as { navigation?: HistoryEntries };
  const index = navigation?.currentEntry?.index;
  const previous = index && navigation?.entries()[index - 1]?.url;
  return Boolean(previous) && new URL(String(previous)).pathname === path;
}
