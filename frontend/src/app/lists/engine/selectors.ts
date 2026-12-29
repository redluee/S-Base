import type { ListGroup, ListItem, ListOption, ListRun, SList } from "@backend/types/lists";
import type { ListsData } from "./data";
import { byPosition } from "@backend/shared/lists";

export interface ListsIndex {
  lists: SList[];
  list: (id: string) => SList | undefined;
  group: (id: string) => ListGroup | undefined;
  item: (id: string) => ListItem | undefined;
  option: (id: string) => ListOption | undefined;
  run: (id: string) => ListRun | undefined;
  groupsOf: (listId: string) => ListGroup[];
  itemsOf: (listId: string, groupId?: string | null) => ListItem[];
  optionsOf: (itemId: string) => ListOption[];
  openRun: (listId: string) => ListRun | undefined;
  finishedRuns: (listId: string) => ListRun[];
}

function groupBy<T>(rows: T[], keyOf: (row: T) => string): Map<string, T[]> {
  const map = new Map<string, T[]>();
  for (const row of rows) {
    const key = keyOf(row);
    const bucket = map.get(key);
    if (bucket) bucket.push(row);
    else map.set(key, [row]);
  }
  return map;
}

const none: never[] = [];

export function buildIndex(data: ListsData): ListsIndex {
  const lists = [...data.lists].sort(byPosition);
  const groups = groupBy([...data.groups].sort(byPosition), (g) => g.listId);
  const items = groupBy([...data.items].sort(byPosition), (i) => i.listId);
  const runs = groupBy(data.runs, (r) => r.listId);
  const itemById = new Map(data.items.map((i) => [i.id, i]));
  const optionById = new Map(data.items.flatMap((i) => i.options.map((o) => [o.id, o] as const)));
  const listById = new Map(lists.map((l) => [l.id, l]));
  const groupById = new Map(data.groups.map((g) => [g.id, g]));
  const runById = new Map(data.runs.map((r) => [r.id, r]));
  const cache = new Map<string, ListItem[]>();

  return {
    lists,
    list: (id) => listById.get(id),
    group: (id) => groupById.get(id),
    item: (id) => itemById.get(id),
    option: (id) => optionById.get(id),
    run: (id) => runById.get(id),
    groupsOf: (listId) => groups.get(listId) ?? none,
    itemsOf: (listId, groupId) => {
      const all = items.get(listId) ?? none;
      if (groupId === undefined) return all;
      const key = `${listId}|${groupId}`;
      const hit = cache.get(key);
      if (hit) return hit;
      const live = new Set((groups.get(listId) ?? none).map((g) => g.id));
      const picked = all.filter((i) => (groupId === null ? !i.groupId || !live.has(i.groupId) : i.groupId === groupId));
      cache.set(key, picked);
      return picked;
    },
    optionsOf: (itemId) => [...(itemById.get(itemId)?.options ?? none)].sort(byPosition),
    openRun: (listId) => (runs.get(listId) ?? none).find((r) => !r.finishedAt),
    finishedRuns: (listId) =>
      (runs.get(listId) ?? none)
        .filter((r) => r.finishedAt)
        .sort((a, b) => (b.finishedAt ?? "").localeCompare(a.finishedAt ?? "")),
  };
}
