import { buildRunSnapshot } from "@backend/shared/lists";
import { DEFAULT_TODO_ICON, TODO_COLORS } from "@backend/shared/todo";
import type { ListEntity, ListGroup, ListItem, ListOption, ListRun, SList } from "@backend/types/lists";
import type { CheckBody } from "@/lib/api/lists";
import type { ListsData } from "./data";
import { type Bundle, type PutBody, type QueuedOp } from "./ops";

const maxPosition = (rows: { position: number }[]) => rows.reduce((max, row) => Math.max(max, row.position), -1);

function defined<T extends object>(body: T): Partial<T> {
  return Object.fromEntries(Object.entries(body).filter(([, value]) => value !== undefined)) as Partial<T>;
}

function patchOf(body: PutBody): Omit<PutBody, "title"> & { title?: string } {
  const { title, ...rest } = body;
  return { ...defined(rest), ...(typeof title === "string" ? { title } : {}) };
}

function putList(data: ListsData, id: string, body: PutBody): ListsData {
  const found = data.lists.find((row) => row.id === id);
  if (found) return { ...data, lists: data.lists.map((row) => (row.id === id ? { ...found, ...patchOf(body) } : row)) };
  if (!body.name || !body.kind) return data;
  const list: SList = {
    id,
    kind: body.kind,
    style: body.style ?? null,
    name: body.name,
    color: body.color ?? TODO_COLORS[0],
    icon: body.icon ?? DEFAULT_TODO_ICON,
    position: body.position ?? maxPosition(data.lists) + 1,
  };
  return { ...data, lists: [...data.lists, list] };
}

function putGroup(data: ListsData, id: string, body: PutBody): ListsData {
  const found = data.groups.find((row) => row.id === id);
  if (found) return { ...data, groups: data.groups.map((row) => (row.id === id ? { ...found, ...patchOf(body) } : row)) };
  if (!body.listId || !body.name) return data;
  const siblings = data.groups.filter((row) => row.listId === body.listId);
  const group: ListGroup = {
    id,
    listId: body.listId,
    name: body.name,
    schedule: body.schedule ?? "always",
    position: body.position ?? maxPosition(siblings) + 1,
  };
  return { ...data, groups: [...data.groups, group] };
}

function putItem(data: ListsData, id: string, body: PutBody, now: string): ListsData {
  const found = data.items.find((row) => row.id === id);
  if (found) {
    const next: ListItem = { ...found, ...patchOf(body), options: found.options };
    if (body.status !== undefined && body.status !== found.status) next.doneAt = body.status === "done" ? now : null;
    return { ...data, items: data.items.map((row) => (row.id === id ? next : row)) };
  }
  if (!body.listId || !body.title) return data;
  const status = body.status ?? "open";
  const item: ListItem = {
    id,
    listId: body.listId,
    groupId: body.groupId ?? null,
    title: body.title,
    note: body.note ?? "",
    author: body.author ?? null,
    url: body.url ?? null,
    priceCents: body.priceCents ?? null,
    priceMaxCents: body.priceMaxCents ?? null,
    page: body.page ?? null,
    status,
    position: body.position ?? maxPosition(data.items.filter((row) => row.listId === body.listId)) + 1,
    doneAt: status === "done" ? now : null,
    createdAt: now,
    imageUrl: null,
    options: [],
  };
  return { ...data, items: [...data.items, item] };
}

function putOption(data: ListsData, id: string, body: PutBody): ListsData {
  const owner = data.items.find((item) => item.options.some((option) => option.id === id));
  const itemId = owner?.id ?? body.itemId;
  const parent = data.items.find((item) => item.id === itemId);
  if (!parent) return data;
  const existing = parent.options.find((option) => option.id === id);
  let options: ListOption[];
  if (existing) options = parent.options.map((row) => (row.id === id ? { ...existing, ...patchOf(body) } : row));
  else if (body.title) {
    const option: ListOption = {
      id,
      itemId: parent.id,
      title: body.title,
      note: body.note ?? "",
      url: body.url ?? null,
      priceCents: body.priceCents ?? null,
      verdict: body.verdict ?? "open",
      position: body.position ?? maxPosition(parent.options) + 1,
      imageUrl: null,
    };
    options = [...parent.options, option];
  } else return data;
  if (body.verdict === "chosen") {
    options = options.map((row) => (row.id !== id && row.verdict === "chosen" ? { ...row, verdict: "open" } : row));
  }
  return { ...data, items: data.items.map((item) => (item.id === parent.id ? { ...item, options } : item)) };
}

function putRun(data: ListsData, id: string, body: PutBody, now: string): ListsData {
  const found = data.runs.find((row) => row.id === id);
  const base: ListRun | null =
    found ??
    (body.listId
      ? { id, listId: body.listId, title: body.title ?? null, note: body.note ?? "", startedAt: now, finishedAt: null, checks: [], snapshot: null }
      : null);
  if (!base) return data;
  const next: ListRun = { ...base, ...defined({ title: body.title, note: body.note }) };
  if (body.finished === true && !base.finishedAt) {
    const groups = data.groups.filter((group) => group.listId === base.listId);
    const items = data.items.filter((item) => item.listId === base.listId);
    next.finishedAt = now;
    next.snapshot = buildRunSnapshot(groups, items, base.checks, new Date(now));
  } else if (body.finished === false) {
    next.finishedAt = null;
    next.snapshot = null;
  }
  const runs = found ? data.runs.map((row) => (row.id === id ? next : row)) : [...data.runs, next];
  return { ...data, runs };
}

function applyPut(data: ListsData, entity: ListEntity, id: string, body: PutBody, now: string): ListsData {
  if (entity === "lists") return putList(data, id, body);
  if (entity === "groups") return putGroup(data, id, body);
  if (entity === "items") return putItem(data, id, body, now);
  if (entity === "options") return putOption(data, id, body);
  return putRun(data, id, body, now);
}

function applyDelete(data: ListsData, entity: ListEntity, id: string): ListsData {
  if (entity === "lists") {
    return {
      lists: data.lists.filter((row) => row.id !== id),
      groups: data.groups.filter((row) => row.listId !== id),
      items: data.items.filter((row) => row.listId !== id),
      runs: data.runs.filter((row) => row.listId !== id),
    };
  }
  if (entity === "groups") {
    return {
      ...data,
      groups: data.groups.filter((row) => row.id !== id),
      items: data.items.map((row) => (row.groupId === id ? { ...row, groupId: null } : row)),
    };
  }
  if (entity === "items") return { ...data, items: data.items.filter((row) => row.id !== id) };
  if (entity === "options") {
    return { ...data, items: data.items.map((item) => ({ ...item, options: item.options.filter((o) => o.id !== id) })) };
  }
  return { ...data, runs: data.runs.filter((row) => row.id !== id) };
}

function insertMissing<T extends { id: string }>(rows: T[], extra: T[]): T[] {
  const have = new Set(rows.map((row) => row.id));
  return [...rows, ...extra.filter((row) => !have.has(row.id))];
}

function applyRestore(data: ListsData, bundle: Bundle): ListsData {
  const lists = insertMissing(data.lists, bundle.lists);
  const listIds = new Set(lists.map((row) => row.id));
  const items = insertMissing(data.items, bundle.items.filter((row) => listIds.has(row.listId))).map((item) => {
    const extra = bundle.options.filter((option) => option.itemId === item.id);
    return extra.length > 0 ? { ...item, options: insertMissing(item.options, extra) } : item;
  });
  return {
    lists,
    groups: insertMissing(data.groups, bundle.groups.filter((row) => listIds.has(row.listId))),
    items,
    runs: insertMissing(data.runs, bundle.runs.filter((row) => listIds.has(row.listId))),
  };
}

function applyCheck(data: ListsData, runId: string, body: CheckBody): ListsData {
  const runs = data.runs.map((run) => {
    if (run.id !== runId || run.finishedAt) return run;
    const rest = run.checks.filter((c) => !(c.itemId === body.itemId && c.day === body.day));
    return { ...run, checks: body.checked ? [...rest, { itemId: body.itemId, day: body.day }] : rest };
  });
  return { ...data, runs };
}

export function applyOp(data: ListsData, op: QueuedOp, now: string = new Date().toISOString()): ListsData {
  if (op.kind === "put") return applyPut(data, op.entity, op.id, op.body, now);
  if (op.kind === "delete") return applyDelete(data, op.entity, op.id);
  if (op.kind === "restore") return applyRestore(data, op.body);
  return applyCheck(data, op.id, op.body);
}

export function applyAll(data: ListsData, ops: QueuedOp[], now?: string): ListsData {
  return ops.reduce((acc, op) => applyOp(acc, op, now), data);
}
