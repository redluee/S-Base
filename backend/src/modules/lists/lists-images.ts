import { and, eq } from "drizzle-orm";
import db from "../../db/client";
import { listItems, listOptions, lists } from "../../db/schema";
import type { ListItem, ListOption } from "../../types/lists";
import { NotFoundError } from "../../utils/errors";
import { IMAGE_EXTENSIONS, removeUpload, saveUpload } from "../../utils/uploads";
import { loadItem } from "./lists-items";
import { activeItem, ownedOption, toOption } from "./lists-records";

export const LIST_IMAGE_MAX_BYTES = 10 * 1024 * 1024;

function activeOption(userId: number, id: string) {
  const option = ownedOption(userId, id);
  if (option.deletedAt) throw new NotFoundError("lists.optionNotFound");
  activeItem(userId, option.itemId);
  return option;
}

async function discard(filename: string | null): Promise<void> {
  if (filename) await removeUpload(filename);
}

export class ListsImages {
  isOwnedBy(userId: number, filename: string): boolean {
    const item = db
      .select({ id: listItems.id })
      .from(listItems)
      .innerJoin(lists, eq(lists.id, listItems.listId))
      .where(and(eq(listItems.imageFile, filename), eq(lists.userId, userId)))
      .get();
    if (item) return true;
    const option = db
      .select({ id: listOptions.id })
      .from(listOptions)
      .innerJoin(listItems, eq(listItems.id, listOptions.itemId))
      .innerJoin(lists, eq(lists.id, listItems.listId))
      .where(and(eq(listOptions.imageFile, filename), eq(lists.userId, userId)))
      .get();
    return option !== undefined;
  }

  async setItemImage(userId: number, id: string, body: unknown): Promise<ListItem> {
    const item = activeItem(userId, id);
    const saved = await saveUpload(body, "lists", IMAGE_EXTENSIONS, LIST_IMAGE_MAX_BYTES);
    try {
      db.update(listItems).set({ imageFile: saved.filename }).where(eq(listItems.id, id)).run();
    } catch (error) {
      await discard(saved.filename);
      throw error;
    }
    await discard(item.imageFile);
    return loadItem(id);
  }

  async clearItemImage(userId: number, id: string): Promise<ListItem> {
    const item = activeItem(userId, id);
    db.update(listItems).set({ imageFile: null }).where(eq(listItems.id, id)).run();
    await discard(item.imageFile);
    return loadItem(id);
  }

  async setOptionImage(userId: number, id: string, body: unknown): Promise<ListOption> {
    const option = activeOption(userId, id);
    const saved = await saveUpload(body, "lists", IMAGE_EXTENSIONS, LIST_IMAGE_MAX_BYTES);
    try {
      db.update(listOptions).set({ imageFile: saved.filename }).where(eq(listOptions.id, id)).run();
    } catch (error) {
      await discard(saved.filename);
      throw error;
    }
    await discard(option.imageFile);
    return toOption(ownedOption(userId, id));
  }

  async clearOptionImage(userId: number, id: string): Promise<ListOption> {
    const option = activeOption(userId, id);
    db.update(listOptions).set({ imageFile: null }).where(eq(listOptions.id, id)).run();
    await discard(option.imageFile);
    return toOption(ownedOption(userId, id));
  }
}
