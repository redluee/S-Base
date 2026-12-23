import type { ListsSnapshot } from "@backend/types/lists";

export type ListsData = ListsSnapshot;

export const EMPTY_DATA: ListsData = { lists: [], groups: [], items: [], runs: [] };
