import type { SList } from "@backend/types/lists";
import type { ListsIndex } from "./selectors";

export type SearchHitKind = "list" | "group" | "item" | "option";

export interface SearchHit {
  kind: SearchHitKind;
  id: string;
  listId: string;
  itemId: string | null;
  title: string;
  detail: string | null;
}

export interface SearchGroup {
  list: SList;
  hits: SearchHit[];
}

export function fold(value: string): string {
  return value.normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase();
}

export function matches(terms: string[], ...fields: (string | null | undefined)[]): boolean {
  const haystack = fold(fields.filter(Boolean).join(" \n "));
  return terms.every((term) => haystack.includes(term));
}

export const SEARCH_LIMIT = 60;

export function searchAll(index: ListsIndex, query: string, limit = SEARCH_LIMIT): SearchGroup[] {
  const terms = fold(query).split(/\s+/).filter(Boolean);
  if (terms.length === 0) return [];
  let budget = limit;
  const out: SearchGroup[] = [];
  for (const list of index.lists) {
    const hits: SearchHit[] = [];
    if (matches(terms, list.name)) {
      hits.push({ kind: "list", id: list.id, listId: list.id, itemId: null, title: list.name, detail: null });
    }
    for (const group of index.groupsOf(list.id)) {
      if (matches(terms, group.name)) {
        hits.push({ kind: "group", id: group.id, listId: list.id, itemId: null, title: group.name, detail: list.name });
      }
    }
    for (const item of index.itemsOf(list.id)) {
      const group = item.groupId ? index.group(item.groupId) : undefined;
      if (matches(terms, item.title, item.note, item.author, item.url, group?.name)) {
        hits.push({
          kind: "item",
          id: item.id,
          listId: list.id,
          itemId: item.id,
          title: item.title,
          detail: item.author ?? group?.name ?? null,
        });
      }
      for (const option of index.optionsOf(item.id)) {
        if (matches(terms, option.title, option.note, option.url)) {
          hits.push({ kind: "option", id: option.id, listId: list.id, itemId: item.id, title: option.title, detail: item.title });
        }
      }
    }
    if (hits.length === 0) continue;
    const kept = hits.slice(0, budget);
    out.push({ list, hits: kept });
    budget -= kept.length;
    if (budget <= 0) break;
  }
  return out;
}
