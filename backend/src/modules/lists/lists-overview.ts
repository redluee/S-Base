import { and, asc, desc, eq, isNull } from "drizzle-orm";
import db from "../../db/client";
import { listGroups, listItems, listOptions, listRuns, lists } from "../../db/schema";
import type { ListOption, ListsSnapshot } from "../../types/lists";
import { toItem } from "./lists-items";
import { hydrateRuns } from "./lists-runs";
import { type RunRow, toGroup, toList, toOption } from "./lists-records";

export const FINISHED_RUNS_PER_LIST = 50;

export class ListsOverview {
  snapshot(userId: number): ListsSnapshot {
    const listRows = db
      .select()
      .from(lists)
      .where(and(eq(lists.userId, userId), isNull(lists.deletedAt)))
      .orderBy(asc(lists.position))
      .all();
    const groupRows = db
      .select({ row: listGroups })
      .from(listGroups)
      .innerJoin(lists, eq(lists.id, listGroups.listId))
      .where(and(eq(lists.userId, userId), isNull(lists.deletedAt), isNull(listGroups.deletedAt)))
      .orderBy(asc(listGroups.position))
      .all()
      .map((entry) => entry.row);
    const itemRows = db
      .select({ row: listItems })
      .from(listItems)
      .innerJoin(lists, eq(lists.id, listItems.listId))
      .where(and(eq(lists.userId, userId), isNull(lists.deletedAt), isNull(listItems.deletedAt)))
      .orderBy(asc(listItems.position))
      .all()
      .map((entry) => entry.row);
    const optionRows = db
      .select({ row: listOptions })
      .from(listOptions)
      .innerJoin(listItems, eq(listItems.id, listOptions.itemId))
      .innerJoin(lists, eq(lists.id, listItems.listId))
      .where(
        and(
          eq(lists.userId, userId),
          isNull(lists.deletedAt),
          isNull(listItems.deletedAt),
          isNull(listOptions.deletedAt),
        ),
      )
      .orderBy(asc(listOptions.position))
      .all()
      .map((entry) => entry.row);
    const optionsByItem = new Map<string, ListOption[]>();
    for (const row of optionRows)
      optionsByItem.set(row.itemId, [...(optionsByItem.get(row.itemId) ?? []), toOption(row)]);
    const runRows = db
      .select({ row: listRuns })
      .from(listRuns)
      .innerJoin(lists, eq(lists.id, listRuns.listId))
      .where(and(eq(lists.userId, userId), isNull(lists.deletedAt), isNull(listRuns.deletedAt)))
      .orderBy(desc(listRuns.finishedAt), desc(listRuns.startedAt))
      .all()
      .map((entry) => entry.row);
    const finishedSeen = new Map<string, number>();
    const keptRuns = runRows.filter((row: RunRow) => {
      if (row.finishedAt === null) return true;
      const seen = finishedSeen.get(row.listId) ?? 0;
      finishedSeen.set(row.listId, seen + 1);
      return seen < FINISHED_RUNS_PER_LIST;
    });
    return {
      lists: listRows.map(toList),
      groups: groupRows.map(toGroup),
      items: itemRows.map((row) => toItem(row, optionsByItem.get(row.id) ?? [])),
      runs: hydrateRuns(keptRuns),
    };
  }
}
