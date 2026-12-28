import type { ListGroup, ListItem, ListOption, ListRun, SList } from "@backend/types/lists";
import type { ListsData } from "./data";

let counter = 0;
export const testId = (): string => {
  counter += 1;
  return `00000000-0000-4000-8000-${String(counter).padStart(12, "0")}`;
};

export const makeList = (over: Partial<SList> = {}): SList => ({
  id: testId(),
  kind: "wishlist",
  style: null,
  name: "Verjaardag",
  color: "coral",
  icon: "heart",
  position: 0,
  ...over,
});

export const makeGroup = (listId: string, over: Partial<ListGroup> = {}): ListGroup => ({
  id: testId(),
  listId,
  name: "Groep",
  schedule: "always",
  position: 0,
  ...over,
});

export const makeItem = (listId: string, over: Partial<ListItem> = {}): ListItem => ({
  id: testId(),
  listId,
  groupId: null,
  title: "Broodrooster",
  note: "",
  author: null,
  url: null,
  priceCents: null,
  priceMaxCents: null,
  page: null,
  status: "open",
  position: 0,
  doneAt: null,
  createdAt: "2026-01-01T10:00:00.000Z",
  imageUrl: null,
  options: [],
  ...over,
});

export const makeOption = (itemId: string, over: Partial<ListOption> = {}): ListOption => ({
  id: testId(),
  itemId,
  title: "Optie",
  note: "",
  url: null,
  priceCents: null,
  verdict: "open",
  position: 0,
  imageUrl: null,
  ...over,
});

export const makeRun = (listId: string, over: Partial<ListRun> = {}): ListRun => ({
  id: testId(),
  listId,
  title: null,
  note: "",
  startedAt: "2026-01-01T10:00:00.000Z",
  finishedAt: null,
  checks: [],
  snapshot: null,
  ...over,
});

export const makeData = (over: Partial<ListsData> = {}): ListsData => ({
  lists: [],
  groups: [],
  items: [],
  runs: [],
  ...over,
});
