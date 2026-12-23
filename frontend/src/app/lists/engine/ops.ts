import type { EntityPatches, ListEntity, ListGroup, ListItem, ListOption, ListRun, SList } from "@backend/types/lists";
import type { CheckBody } from "@/lib/api/lists";
import { ApiError } from "@/lib/api/core";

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

export type QueuedOp =
  | { entity: ListEntity; id: string; kind: "put"; body: PutBody }
  | { entity: ListEntity; id: string; kind: "delete"; body: null }
  | { entity: ListEntity; id: string; kind: "restore"; body: Bundle }
  | { entity: "runs"; id: string; kind: "check"; body: CheckBody };

export type FailureKind = "transient" | "permanent" | "unauthorized";

export function classifyError(err: unknown): FailureKind {
  if (!(err instanceof ApiError)) return "transient";
  if (err.status === 401) return "unauthorized";
  if (err.status === 0 || err.status === 408 || err.status === 425 || err.status === 429 || err.status >= 500) {
    return "transient";
  }
  return err.status >= 400 ? "permanent" : "transient";
}

const REFERENCES = ["listId", "groupId", "itemId"] as const;

function referencesOf(body: PutBody): string[] {
  return REFERENCES.flatMap((key) => {
    const value = body[key];
    return typeof value === "string" ? [value] : [];
  });
}

function defined<T extends object>(body: T): T {
  const entries = Object.entries(body).filter(([, value]) => value !== undefined);
  return Object.fromEntries(entries) as T;
}

export function mergePuts(older: PutBody, newer: PutBody): PutBody {
  return { ...defined(older), ...defined(newer) };
}

export function enqueueOp(queue: QueuedOp[], op: QueuedOp): QueuedOp[] {
  if (op.kind !== "put") return [...queue, op];
  for (let i = queue.length - 1; i >= 0; i -= 1) {
    const earlier = queue[i];
    if (earlier.entity === op.entity && earlier.id === op.id) {
      if (earlier.kind !== "put") break;
      const between = queue.slice(i + 1);
      const touched = new Set(between.map((other) => other.id));
      if (referencesOf(op.body).some((ref) => touched.has(ref))) break;
      const merged: QueuedOp = { ...earlier, body: mergePuts(earlier.body, op.body) };
      return [...queue.slice(0, i), merged, ...between];
    }
  }
  return [...queue, op];
}
