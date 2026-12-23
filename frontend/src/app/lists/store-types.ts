import type { TodoColor, TodoIcon } from "@backend/shared/todo";
import type { CollectionStyle, GroupSchedule, ItemStatus, ListKind } from "@backend/shared/lists";
import type {
  EntityPatches,
  ListEntity,
  ListGroup,
  ListItem,
  ListOption,
  ListRun,
  SList,
} from "@backend/types/lists";
import type { Move } from "@/components/motion/reorder-helpers";
import type { Bundle } from "./engine/ops";

export interface ListInput {
  name: string;
  kind: ListKind;
  style?: CollectionStyle | null;
  color: TodoColor;
  icon: TodoIcon;
}

export interface GroupInput {
  name: string;
  schedule?: GroupSchedule;
}

export interface ItemInput {
  title: string;
  groupId?: string | null;
  note?: string;
  author?: string | null;
  url?: string | null;
  priceCents?: number | null;
  priceMaxCents?: number | null;
  status?: ItemStatus;
  at?: "start" | "end";
}

export interface OptionInput {
  title: string;
  note?: string;
  url?: string | null;
  priceCents?: number | null;
}

export type UndoEntry =
  | { kind: "delete"; key: string; bundle: Bundle; entity: ListEntity; id: string }
  | { kind: "status"; key: string; itemId: string; from: ItemStatus }
  | { kind: "finish"; key: string; runId: string };

export interface ListsActions {
  createList: (input: ListInput) => SList;
  createGroup: (listId: string, input: GroupInput) => ListGroup;
  createItem: (listId: string, input: ItemInput) => ListItem;
  createItems: (listId: string, inputs: ItemInput[]) => ListItem[];
  createOption: (itemId: string, input: OptionInput) => ListOption;
  patch: <E extends ListEntity>(entity: E, id: string, patch: EntityPatches[E]) => void;
  remove: (entity: ListEntity, id: string) => void;
  restore: (entity: ListEntity, id: string, bundle: Bundle) => void;
  move: (entity: ListEntity, id: string, move: Move<string>) => void;
  moveItem: (itemId: string, groupId: string | null, move?: Move<string>) => void;
  setStatus: (itemId: string, status: ItemStatus, withUndo?: boolean) => void;
  complete: (itemId: string) => void;
  reopen: (itemId: string) => void;
  startRun: (listId: string, title?: string | null) => ListRun;
  finishRun: (runId: string) => void;
  reopenRun: (runId: string) => void;
  newRun: (listId: string, title?: string | null) => ListRun;
  toggleCheck: (listId: string, itemId: string, checked?: boolean) => void;
  check: (runId: string, itemId: string, day: string, checked: boolean) => void;
  preview: (id: string, silent?: boolean) => Promise<boolean>;
  uploadImage: (id: string, file: Blob) => Promise<boolean>;
  removeImage: (id: string) => Promise<boolean>;
  refresh: () => Promise<void>;
  clearError: () => void;
}

export type LoadStatus = "loading" | "ready" | "error";
