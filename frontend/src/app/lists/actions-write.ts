import { byPosition } from "@backend/shared/lists";
import { newId } from "@/lib/ids";
import { bundleOf } from "./engine/bundle";
import type { ListsData } from "./engine/data";
import { edgePosition, planMove } from "./engine/positions";
import type { PutBody, QueuedOp } from "./engine/ops";
import { buildIndex, type ListsIndex } from "./engine/selectors";
import type { ListsActions, UndoEntry } from "./store-types";

export interface ActionContext {
  commit: (ops: QueuedOp[]) => void;
  data: () => ListsData;
  pushUndo: (entry: UndoEntry) => void;
}

export const put = (entity: QueuedOp["entity"], id: string, body: PutBody): QueuedOp => ({ entity, id, kind: "put", body });

export function siblingsOf(index: ListsIndex, data: ListsData, entity: QueuedOp["entity"], id: string) {
  if (entity === "lists") return index.lists;
  if (entity === "groups") {
    const group = index.group(id);
    return group ? index.groupsOf(group.listId) : [];
  }
  if (entity === "items") {
    const item = index.item(id);
    return item ? index.itemsOf(item.listId, item.groupId ?? null) : [];
  }
  if (entity === "options") {
    const owner = data.items.find((item) => item.options.some((option) => option.id === id));
    return owner ? index.optionsOf(owner.id) : [];
  }
  return [];
}

type WriteActions = Pick<
  ListsActions,
  | "createList"
  | "createGroup"
  | "createItem"
  | "createItems"
  | "createOption"
  | "patch"
  | "remove"
  | "restore"
  | "move"
  | "moveItem"
  | "setStatus"
  | "complete"
  | "reopen"
>;

export function createWriteActions(ctx: ActionContext): WriteActions {
  const index = () => buildIndex(ctx.data());
  const get = <T>(row: T | undefined): T => {
    if (!row) throw new Error("lists: row missing right after create");
    return row;
  };

  const createItems: WriteActions["createItems"] = (listId, inputs) => {
    const ix = index();
    const next = new Map<string, number>();
    const ids: string[] = [];
    const ops = inputs.map((input) => {
      const groupId = input.groupId ?? null;
      const key = String(groupId);
      const at = input.at ?? "end";
      const start = next.get(`${key}|${at}`) ?? edgePosition(ix.itemsOf(listId, groupId), at);
      next.set(`${key}|${at}`, at === "end" ? start + 1 : start - 1);
      const id = newId();
      ids.push(id);
      const fields = { ...input };
      delete fields.at;
      return put("items", id, { ...fields, listId, groupId, position: start });
    });
    ctx.commit(ops);
    const after = buildIndex(ctx.data());
    return ids.map((id) => get(after.item(id)));
  };

  const setStatus: WriteActions["setStatus"] = (itemId, status, withUndo = true) => {
    const item = index().item(itemId);
    if (!item || item.status === status) return;
    ctx.commit([put("items", itemId, { status })]);
    if (withUndo) ctx.pushUndo({ kind: "status", key: `status:${itemId}`, itemId, from: item.status });
  };

  return {
    createList: (input) => {
      const id = newId();
      const position = edgePosition(index().lists);
      const { style, ...rest } = input;
      const collection = input.kind === "collection" ? { style: style ?? "plain" } : {};
      ctx.commit([put("lists", id, { ...rest, ...collection, position })]);
      return get(index().list(id));
    },
    createGroup: (listId, input) => {
      const id = newId();
      const position = edgePosition(index().groupsOf(listId));
      ctx.commit([put("groups", id, { listId, name: input.name, schedule: input.schedule ?? "always", position })]);
      return get(index().group(id));
    },
    createItem: (listId, input) => get(createItems(listId, [input])[0]),
    createItems,
    createOption: (itemId, input) => {
      const id = newId();
      const position = edgePosition(index().optionsOf(itemId));
      ctx.commit([put("options", id, { ...input, itemId, position })]);
      return get(index().option(id));
    },
    patch: (entity, id, patch) => ctx.commit([put(entity, id, patch)]),
    remove: (entity, id) => {
      const bundle = bundleOf(ctx.data(), entity, id);
      if (!bundle) return;
      ctx.commit([{ entity, id, kind: "delete", body: null }]);
      ctx.pushUndo({ kind: "delete", key: `${entity}:${id}`, bundle, entity, id });
    },
    restore: (entity, id, bundle) => ctx.commit([{ entity, id, kind: "restore", body: bundle }]),
    move: (entity, id, move) => {
      const ix = index();
      const plan = planMove(siblingsOf(ix, ctx.data(), entity, id), id, move);
      if (plan) ctx.commit(plan.map((update) => put(entity, update.id, { position: update.position })));
    },
    moveItem: (itemId, groupId, move) => {
      const ix = index();
      const item = ix.item(itemId);
      if (!item) return;
      const target = ix.itemsOf(item.listId, groupId).filter((row) => row.id !== itemId);
      const sorted = [...target].sort(byPosition);
      let position = edgePosition(sorted);
      if (move) {
        const probe = planMove([...sorted, { id: itemId, position: Number.POSITIVE_INFINITY }], itemId, move);
        const own = probe?.find((update) => update.id === itemId);
        if (own) position = own.position;
        const others = probe?.filter((update) => update.id !== itemId) ?? [];
        if (others.length > 0) ctx.commit(others.map((update) => put("items", update.id, { position: update.position })));
      }
      ctx.commit([put("items", itemId, { groupId, position })]);
    },
    setStatus,
    complete: (itemId) => setStatus(itemId, "done", true),
    reopen: (itemId) => setStatus(itemId, "open", false),
  };
}
