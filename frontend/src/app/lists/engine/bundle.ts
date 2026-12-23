import type { ListEntity } from "@backend/types/lists";
import type { ListsData } from "./data";
import type { Bundle } from "./ops";

export const emptyBundle = (): Bundle => ({ lists: [], groups: [], items: [], options: [], runs: [] });

export function bundleOf(data: ListsData, entity: ListEntity, id: string): Bundle | null {
  const out = emptyBundle();
  if (entity === "lists") {
    const list = data.lists.find((row) => row.id === id);
    if (!list) return null;
    out.lists = [list];
    out.groups = data.groups.filter((row) => row.listId === id);
    out.items = data.items.filter((row) => row.listId === id);
    out.runs = data.runs.filter((row) => row.listId === id);
  } else if (entity === "groups") {
    const group = data.groups.find((row) => row.id === id);
    if (!group) return null;
    out.groups = [group];
  } else if (entity === "items") {
    const item = data.items.find((row) => row.id === id);
    if (!item) return null;
    out.items = [item];
  } else if (entity === "options") {
    const option = data.items.flatMap((item) => item.options).find((row) => row.id === id);
    if (!option) return null;
    out.options = [option];
  } else {
    const run = data.runs.find((row) => row.id === id);
    if (!run) return null;
    out.runs = [run];
  }
  return out;
}
