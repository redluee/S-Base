import { eq } from "drizzle-orm";
import db from "../../db/client";
import { listGroups, lists } from "../../db/schema";
import type { CollectionStyle, ListKind } from "../../shared/lists";
import type { GroupPatch, ListGroup, ListPatch, SList } from "../../types/lists";
import { NotFoundError, ValidationError } from "../../utils/errors";
import { cleanName, cleanPosition, nowIso } from "./lists-validation";
import {
  activeList,
  exists,
  findGroup,
  findList,
  nextGroupPosition,
  nextListPosition,
  toGroup,
  toList,
} from "./lists-records";

function resolveStyle(kind: ListKind, style: CollectionStyle | null | undefined, fallback: CollectionStyle | null) {
  if (kind !== "collection") {
    if (style) throw new ValidationError("lists.styleNotAllowed");
    return null;
  }
  if (style === null) throw new ValidationError("lists.styleRequired");
  return style ?? fallback ?? "plain";
}

export class ListsCatalog {
  upsertList(userId: number, id: string, patch: ListPatch): SList {
    return db.transaction(() => {
      const existing = findList(userId, id);
      if (!existing) {
        if (exists(lists, id)) throw new NotFoundError("lists.listNotFound");
        if (patch.name === undefined || patch.kind === undefined) throw new ValidationError("lists.createIncomplete");
        const row = db
          .insert(lists)
          .values({
            id,
            userId,
            kind: patch.kind,
            style: resolveStyle(patch.kind, patch.style, null),
            name: cleanName(patch.name),
            color: patch.color ?? "blue",
            icon: patch.icon ?? "folder",
            position: patch.position === undefined ? nextListPosition(userId) : cleanPosition(patch.position),
            createdAt: nowIso(),
          })
          .returning()
          .get();
        return toList(row);
      }
      if (patch.kind !== undefined && patch.kind !== existing.kind) throw new ValidationError("lists.kindImmutable");
      const changes = {
        ...(patch.name !== undefined ? { name: cleanName(patch.name) } : {}),
        ...(patch.style !== undefined ? { style: resolveStyle(existing.kind, patch.style, existing.style) } : {}),
        ...(patch.color !== undefined ? { color: patch.color } : {}),
        ...(patch.icon !== undefined ? { icon: patch.icon } : {}),
        ...(patch.position !== undefined ? { position: cleanPosition(patch.position) } : {}),
      };
      if (Object.keys(changes).length === 0) return toList(existing);
      return toList(db.update(lists).set(changes).where(eq(lists.id, id)).returning().get());
    });
  }

  upsertGroup(userId: number, id: string, patch: GroupPatch): ListGroup {
    return db.transaction(() => {
      const existing = findGroup(userId, id);
      if (!existing) {
        if (exists(listGroups, id)) throw new NotFoundError("lists.groupNotFound");
        if (patch.listId === undefined || patch.name === undefined) throw new ValidationError("lists.createIncomplete");
        const list = activeList(userId, patch.listId);
        const row = db
          .insert(listGroups)
          .values({
            id,
            listId: list.id,
            name: cleanName(patch.name),
            schedule: patch.schedule ?? "always",
            position: patch.position === undefined ? nextGroupPosition(list.id) : cleanPosition(patch.position),
          })
          .returning()
          .get();
        return toGroup(row);
      }
      if (patch.listId !== undefined && patch.listId !== existing.listId) {
        throw new ValidationError("lists.parentImmutable");
      }
      const changes = {
        ...(patch.name !== undefined ? { name: cleanName(patch.name) } : {}),
        ...(patch.schedule !== undefined ? { schedule: patch.schedule } : {}),
        ...(patch.position !== undefined ? { position: cleanPosition(patch.position) } : {}),
      };
      if (Object.keys(changes).length === 0) return toGroup(existing);
      return toGroup(db.update(listGroups).set(changes).where(eq(listGroups.id, id)).returning().get());
    });
  }
}
