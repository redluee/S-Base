import { and, eq, isNull } from "drizzle-orm";
import db from "../../db/client";
import { listGroups, listItems, listOptions, listRuns, lists } from "../../db/schema";
import type { ListEntity, ListGroup, ListItem, ListOption, ListRun, SList } from "../../types/lists";
import { ConflictError } from "../../utils/errors";
import { loadItem } from "./lists-items";
import { openRunOf, loadRun } from "./lists-runs";
import { nowIso } from "./lists-validation";
import { ownedGroup, ownedItem, ownedList, ownedOption, ownedRun, toGroup, toList, toOption } from "./lists-records";

export type ListsEntityResult = SList | ListGroup | ListItem | ListOption | ListRun;

export class ListsLifecycle {
  remove(userId: number, entity: ListEntity, id: string): { success: true } {
    db.transaction(() => {
      const now = nowIso();
      if (entity === "lists") {
        const row = ownedList(userId, id);
        db.update(lists)
          .set({ deletedAt: row.deletedAt ?? now })
          .where(eq(lists.id, id))
          .run();
      } else if (entity === "groups") {
        const row = ownedGroup(userId, id);
        db.update(listGroups)
          .set({ deletedAt: row.deletedAt ?? now })
          .where(eq(listGroups.id, id))
          .run();
        db.update(listItems)
          .set({ groupId: null })
          .where(and(eq(listItems.groupId, id), isNull(listItems.deletedAt)))
          .run();
      } else if (entity === "items") {
        const row = ownedItem(userId, id);
        db.update(listItems)
          .set({ deletedAt: row.deletedAt ?? now })
          .where(eq(listItems.id, id))
          .run();
      } else if (entity === "options") {
        const row = ownedOption(userId, id);
        db.update(listOptions)
          .set({ deletedAt: row.deletedAt ?? now })
          .where(eq(listOptions.id, id))
          .run();
      } else {
        const row = ownedRun(userId, id);
        db.update(listRuns)
          .set({ deletedAt: row.deletedAt ?? now })
          .where(eq(listRuns.id, id))
          .run();
      }
    });
    return { success: true };
  }

  restore(userId: number, entity: ListEntity, id: string): ListsEntityResult {
    return db.transaction(() => {
      if (entity === "lists") {
        ownedList(userId, id);
        return toList(db.update(lists).set({ deletedAt: null }).where(eq(lists.id, id)).returning().get());
      }
      if (entity === "groups") {
        ownedGroup(userId, id);
        return toGroup(db.update(listGroups).set({ deletedAt: null }).where(eq(listGroups.id, id)).returning().get());
      }
      if (entity === "items") {
        const { groupId } = ownedItem(userId, id);
        const group = groupId === null ? null : ownedGroup(userId, groupId);
        db.update(listItems)
          .set({ deletedAt: null, groupId: group && !group.deletedAt ? group.id : null })
          .where(eq(listItems.id, id))
          .run();
        return loadItem(id);
      }
      if (entity === "options") {
        ownedOption(userId, id);
        return toOption(
          db.update(listOptions).set({ deletedAt: null }).where(eq(listOptions.id, id)).returning().get(),
        );
      }
      const run = ownedRun(userId, id);
      if (run.deletedAt && run.finishedAt === null) {
        const open = openRunOf(run.listId);
        if (open && open.id !== id) throw new ConflictError("lists.runOpen");
      }
      db.update(listRuns).set({ deletedAt: null }).where(eq(listRuns.id, id)).run();
      return loadRun(id);
    });
  }
}
