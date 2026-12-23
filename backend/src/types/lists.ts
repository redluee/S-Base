import type { listChecks, listGroups, listItems, listOptions, listRuns, lists } from "../db/schema/lists";

type ListRow = typeof lists.$inferSelect;
type GroupRow = typeof listGroups.$inferSelect;
type ItemRow = typeof listItems.$inferSelect;
type OptionRow = typeof listOptions.$inferSelect;
type RunRow = typeof listRuns.$inferSelect;

export type SList = Pick<ListRow, "id" | "kind" | "style" | "name" | "color" | "icon" | "position">;
export type ListGroup = Pick<GroupRow, "id" | "listId" | "name" | "schedule" | "position">;
export type ListOption = Pick<
  OptionRow,
  "id" | "itemId" | "title" | "note" | "url" | "priceCents" | "verdict" | "position"
> & { imageUrl: string | null };
export type ListItem = Pick<
  ItemRow,
  | "id"
  | "listId"
  | "groupId"
  | "title"
  | "note"
  | "author"
  | "url"
  | "priceCents"
  | "priceMaxCents"
  | "status"
  | "position"
  | "doneAt"
  | "createdAt"
> & { imageUrl: string | null; options: ListOption[] };
export type ListCheck = Pick<typeof listChecks.$inferSelect, "itemId" | "day">;
export interface RunSnapshotGroup {
  name: string | null;
  items: { title: string; checked: boolean }[];
}
export type ListRun = Pick<RunRow, "id" | "listId" | "title" | "note" | "startedAt" | "finishedAt"> & {
  checks: ListCheck[];
  snapshot: RunSnapshotGroup[] | null;
};

export interface ListsSnapshot {
  lists: SList[];
  groups: ListGroup[];
  items: ListItem[];
  runs: ListRun[];
}

export type ListPatch = Partial<Omit<SList, "id">>;
export type GroupPatch = Partial<Omit<ListGroup, "id">>;
export type ItemPatch = Partial<Omit<ListItem, "id" | "imageUrl" | "options" | "doneAt" | "createdAt">>;
export type OptionPatch = Partial<Omit<ListOption, "id" | "imageUrl">>;
export type RunPatch = Partial<Pick<ListRun, "listId" | "title" | "note">> & { finished?: boolean };

export type ListEntity = "lists" | "groups" | "items" | "options" | "runs";
export interface EntityPatches {
  lists: ListPatch;
  groups: GroupPatch;
  items: ItemPatch;
  options: OptionPatch;
  runs: RunPatch;
}
