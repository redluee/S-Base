import { and, eq, isNull, ne } from "drizzle-orm";
import db from "../../db/client";
import { listGroups, listItems, listOptions } from "../../db/schema";
import type { ItemPatch, ListItem, ListOption, OptionPatch } from "../../types/lists";
import { NotFoundError, ValidationError } from "../../utils/errors";
import {
  checkPriceRange,
  cleanAuthor,
  cleanNote,
  cleanPage,
  cleanPosition,
  cleanPrice,
  cleanTitle,
  cleanUrl,
  nowIso,
} from "./lists-validation";
import {
  activeItem,
  activeList,
  exists,
  findItem,
  findOption,
  imageUrlOf,
  type ItemRow,
  nextItemPosition,
  nextOptionPosition,
  toOption,
} from "./lists-records";

export function toItem(row: ItemRow, options: ListOption[]): ListItem {
  return {
    id: row.id,
    listId: row.listId,
    groupId: row.groupId,
    title: row.title,
    note: row.note,
    author: row.author,
    url: row.url,
    priceCents: row.priceCents,
    priceMaxCents: row.priceMaxCents,
    page: row.page,
    status: row.status,
    position: row.position,
    doneAt: row.doneAt,
    createdAt: row.createdAt,
    imageUrl: imageUrlOf(row.imageFile),
    options,
  };
}

export function loadItem(id: string): ListItem {
  const row = db.select().from(listItems).where(eq(listItems.id, id)).get();
  if (!row) throw new NotFoundError("lists.itemNotFound");
  const options = db
    .select()
    .from(listOptions)
    .where(and(eq(listOptions.itemId, id), isNull(listOptions.deletedAt)))
    .orderBy(listOptions.position)
    .all();
  return toItem(row, options.map(toOption));
}

function checkGroup(listId: string, groupId: string | null): string | null {
  if (groupId === null) return null;
  const group = db.select().from(listGroups).where(eq(listGroups.id, groupId)).get();
  if (!group || group.deletedAt) throw new NotFoundError("lists.groupNotFound");
  if (group.listId !== listId) throw new ValidationError("lists.groupListMismatch");
  return group.id;
}

export class ListsItems {
  upsertItem(userId: number, id: string, patch: ItemPatch): ListItem {
    return db.transaction(() => {
      const existing = findItem(userId, id);
      if (existing) return this.patchItem(existing, patch);
      if (exists(listItems, id)) throw new NotFoundError("lists.itemNotFound");
      if (patch.listId === undefined || patch.title === undefined) throw new ValidationError("lists.createIncomplete");
      const list = activeList(userId, patch.listId);
      const priceCents = cleanPrice(patch.priceCents ?? null);
      const priceMaxCents = cleanPrice(patch.priceMaxCents ?? null);
      checkPriceRange(priceCents, priceMaxCents);
      const status = patch.status ?? "open";
      db.insert(listItems)
        .values({
          id,
          listId: list.id,
          groupId: checkGroup(list.id, patch.groupId ?? null),
          title: cleanTitle(patch.title),
          note: cleanNote(patch.note ?? ""),
          author: cleanAuthor(patch.author ?? null),
          url: cleanUrl(patch.url ?? null),
          priceCents,
          priceMaxCents,
          page: cleanPage(patch.page ?? null),
          status,
          position: patch.position === undefined ? nextItemPosition(list.id) : cleanPosition(patch.position),
          doneAt: status === "done" ? nowIso() : null,
          createdAt: nowIso(),
        })
        .run();
      return loadItem(id);
    });
  }

  private patchItem(existing: ItemRow, patch: ItemPatch): ListItem {
    if (patch.listId !== undefined && patch.listId !== existing.listId) {
      throw new ValidationError("lists.parentImmutable");
    }
    const priceCents = patch.priceCents === undefined ? existing.priceCents : cleanPrice(patch.priceCents);
    const priceMaxCents =
      patch.priceMaxCents !== undefined
        ? cleanPrice(patch.priceMaxCents)
        : priceCents === null
          ? null
          : existing.priceMaxCents;
    checkPriceRange(priceCents, priceMaxCents);
    const status = patch.status ?? existing.status;
    const doneAt =
      status !== "done" ? null : existing.status === "done" && existing.doneAt ? existing.doneAt : nowIso();
    db.update(listItems)
      .set({
        ...(patch.groupId !== undefined ? { groupId: checkGroup(existing.listId, patch.groupId) } : {}),
        ...(patch.title !== undefined ? { title: cleanTitle(patch.title) } : {}),
        ...(patch.note !== undefined ? { note: cleanNote(patch.note) } : {}),
        ...(patch.author !== undefined ? { author: cleanAuthor(patch.author) } : {}),
        ...(patch.url !== undefined ? { url: cleanUrl(patch.url) } : {}),
        ...(patch.page !== undefined ? { page: cleanPage(patch.page) } : {}),
        ...(patch.position !== undefined ? { position: cleanPosition(patch.position) } : {}),
        priceCents,
        priceMaxCents,
        status,
        doneAt,
      })
      .where(eq(listItems.id, existing.id))
      .run();
    return loadItem(existing.id);
  }

  upsertOption(userId: number, id: string, patch: OptionPatch): ListOption {
    return db.transaction(() => {
      const existing = findOption(userId, id);
      if (!existing) {
        if (exists(listOptions, id)) throw new NotFoundError("lists.optionNotFound");
        if (patch.itemId === undefined || patch.title === undefined)
          throw new ValidationError("lists.createIncomplete");
        const item = activeItem(userId, patch.itemId);
        const row = db
          .insert(listOptions)
          .values({
            id,
            itemId: item.id,
            title: cleanTitle(patch.title),
            note: cleanNote(patch.note ?? ""),
            url: cleanUrl(patch.url ?? null),
            priceCents: cleanPrice(patch.priceCents ?? null),
            verdict: patch.verdict ?? "open",
            position: patch.position === undefined ? nextOptionPosition(item.id) : cleanPosition(patch.position),
          })
          .returning()
          .get();
        if (row.verdict === "chosen") this.releaseSiblings(row.itemId, row.id);
        return toOption(row);
      }
      if (patch.itemId !== undefined && patch.itemId !== existing.itemId) {
        throw new ValidationError("lists.parentImmutable");
      }
      const changes = {
        ...(patch.title !== undefined ? { title: cleanTitle(patch.title) } : {}),
        ...(patch.note !== undefined ? { note: cleanNote(patch.note) } : {}),
        ...(patch.url !== undefined ? { url: cleanUrl(patch.url) } : {}),
        ...(patch.priceCents !== undefined ? { priceCents: cleanPrice(patch.priceCents) } : {}),
        ...(patch.verdict !== undefined ? { verdict: patch.verdict } : {}),
        ...(patch.position !== undefined ? { position: cleanPosition(patch.position) } : {}),
      };
      const row =
        Object.keys(changes).length === 0
          ? existing
          : db.update(listOptions).set(changes).where(eq(listOptions.id, id)).returning().get();
      if (patch.verdict === "chosen") this.releaseSiblings(row.itemId, row.id);
      return toOption(row);
    });
  }

  private releaseSiblings(itemId: string, keepId: string): void {
    db.update(listOptions)
      .set({ verdict: "open" })
      .where(and(eq(listOptions.itemId, itemId), ne(listOptions.id, keepId), eq(listOptions.verdict, "chosen")))
      .run();
  }
}
