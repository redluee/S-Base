import { listsApi } from "@/lib/api/lists";
import type { ListsData } from "./engine/data";
import type { ListsEngine } from "./engine/engine";
import type { ListsActions } from "./store-types";

type OnlineActions = Pick<ListsActions, "preview" | "uploadImage" | "removeImage">;

export interface OnlineContext {
  engine: ListsEngine;
  data: () => ListsData;
  busy: (id: string, on: boolean) => void;
  fail: (err: unknown) => void;
}

type Row = Awaited<ReturnType<typeof listsApi.preview<"items">>>;
type OptionRow = Awaited<ReturnType<typeof listsApi.preview<"options">>>;

function kindOf(data: ListsData, id: string): "items" | "options" | null {
  if (data.items.some((item) => item.id === id)) return "items";
  return data.items.some((item) => item.options.some((option) => option.id === id)) ? "options" : null;
}

function replaceItem(data: ListsData, row: Row): ListsData {
  return { ...data, items: data.items.map((item) => (item.id === row.id ? row : item)) };
}

function replaceOption(data: ListsData, row: OptionRow): ListsData {
  return {
    ...data,
    items: data.items.map((item) =>
      item.id === row.itemId ? { ...item, options: item.options.map((o) => (o.id === row.id ? row : o)) } : item,
    ),
  };
}

export function createOnlineActions(ctx: OnlineContext): OnlineActions {
  async function run(
    id: string,
    items: () => Promise<Row>,
    options: () => Promise<OptionRow>,
    silent = false,
  ): Promise<boolean> {
    const kind = kindOf(ctx.data(), id);
    if (!kind) return false;
    ctx.busy(id, true);
    try {
      if (kind === "items") {
        const row = await ctx.engine.online(items);
        ctx.engine.merge((data) => replaceItem(data, row));
      } else {
        const row = await ctx.engine.online(options);
        ctx.engine.merge((data) => replaceOption(data, row));
      }
      return true;
    } catch (err) {
      if (!silent) ctx.fail(err);
      return false;
    } finally {
      ctx.busy(id, false);
    }
  }

  return {
    preview: (id, silent) =>
      run(id, () => listsApi.preview("items", id), () => listsApi.preview("options", id), silent),
    uploadImage: (id, file) =>
      run(id, () => listsApi.uploadImage("items", id, file), () => listsApi.uploadImage("options", id, file)),
    removeImage: (id) =>
      run(id, () => listsApi.removeImage("items", id), () => listsApi.removeImage("options", id)),
  };
}
