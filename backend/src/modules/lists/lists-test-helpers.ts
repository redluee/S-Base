import db from "../../db/client";
import { lists } from "../../db/schema";
import { setupTestDb } from "../../test-utils";
import type { ListKind } from "../../shared/lists";
import type { ListsService } from ".";

export const newId = () => crypto.randomUUID();

export async function resetLists(): Promise<{ adminId: number; testerId: number }> {
  const users = await setupTestDb();
  db.delete(lists).run();
  return users;
}

export function expectError(run: () => unknown, key: string): void {
  let caught: unknown;
  try {
    run();
  } catch (error) {
    caught = error;
  }
  if (!(caught instanceof Error) || caught.message !== key) {
    throw new Error(`expected ${key}, got ${caught instanceof Error ? caught.message : String(caught)}`);
  }
}

export async function expectErrorAsync(run: () => Promise<unknown>, key: string): Promise<void> {
  await run().then(
    () => {
      throw new Error(`expected ${key}, got success`);
    },
    (error: unknown) => {
      if (!(error instanceof Error) || error.message !== key) throw error;
    },
  );
}

export function seedList(service: ListsService, userId: number, kind: ListKind = "wishlist", name = "Voorbeeld") {
  const id = newId();
  const style = kind === "collection" ? ("plain" as const) : undefined;
  service.catalog.upsertList(userId, id, { kind, name, style });
  return id;
}

export function seedItem(service: ListsService, userId: number, listId: string, title = "Item") {
  const id = newId();
  service.items.upsertItem(userId, id, { listId, title });
  return id;
}
