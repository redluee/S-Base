import type { EntityPatches, ListEntity, ListGroup, ListItem, ListOption, ListRun, SList } from "@backend/types/lists";
import type { CheckBody } from "@/lib/api/lists";
import { ApiError, isUserChanged } from "@/lib/api/core";
import { mergedKeys, type QueuedChange } from "@/lib/offline-queue";

export type PutBody = Omit<ListPatchAll, "title"> & { title?: string | null };
type ListPatchAll = EntityPatches["lists"] &
  EntityPatches["groups"] &
  EntityPatches["items"] &
  EntityPatches["options"] &
  EntityPatches["runs"];

export interface Bundle {
  lists: SList[];
  groups: ListGroup[];
  items: ListItem[];
  options: ListOption[];
  runs: ListRun[];
}

export type QueuedOp = QueuedChange &
  (
    | { entity: ListEntity; id: string; kind: "put"; body: PutBody }
    | { entity: ListEntity; id: string; kind: "delete"; body: null }
    | { entity: ListEntity; id: string; kind: "restore"; body: Bundle }
    | { entity: "runs"; id: string; kind: "check"; body: CheckBody }
  );

export type FailureKind = "transient" | "permanent" | "unauthorized";

export function classifyError(err: unknown): FailureKind {
  if (!(err instanceof ApiError) || isUserChanged(err)) return "transient";
  if (err.status === 401) return "unauthorized";
  if (err.status === 0 || err.status === 408 || err.status === 425 || err.status === 429 || err.status >= 500) {
    return "transient";
  }
  return err.status >= 400 ? "permanent" : "transient";
}

function defined<T extends object>(body: T): T {
  const entries = Object.entries(body).filter(([, value]) => value !== undefined);
  return Object.fromEntries(entries) as T;
}

export function mergePuts(older: PutBody, newer: PutBody): PutBody {
  return { ...defined(older), ...defined(newer) };
}

// Changes to one row only merge when nothing else happened in between: the server reacts to
// some changes by changing other rows, so replaying them in another order ends differently.
export function enqueueOp(queue: QueuedOp[], op: QueuedOp): QueuedOp[] {
  const last = queue.at(-1);
  if (op.kind !== "put" || last?.kind !== "put" || last.entity !== op.entity || last.id !== op.id) return [...queue, op];
  if (op.body.finished !== undefined && last.body.finished !== undefined) return [...queue, op];
  return [...queue.slice(0, -1), { ...last, ...mergedKeys(last, op), body: mergePuts(last.body, op.body) }];
}
