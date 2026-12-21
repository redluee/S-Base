import { and, eq, isNotNull } from "drizzle-orm";
import db from "../../db/client";
import { notesItems } from "../../db/schema/notes";
import { isPurgeDue } from "../../shared/notes";

const CHECK_INTERVAL = 60 * 60_000;

export function trashStamp(previous: number | null, incoming: number | null, now: number): number | null {
  if (incoming === null) return null;
  return previous ?? now;
}

export class NotesTrash {
  private readonly checkedAt = new Map<number, number>();

  dueIds(userId: number, now: number = Date.now()): string[] {
    const last = this.checkedAt.get(userId);
    if (last !== undefined && Math.abs(now - last) < CHECK_INTERVAL) return [];
    this.checkedAt.set(userId, now);
    return db
      .select({ id: notesItems.id, deletedAt: notesItems.deletedAt })
      .from(notesItems)
      .where(and(eq(notesItems.userId, userId), isNotNull(notesItems.deletedAt)))
      .all()
      .filter((row) => isPurgeDue(row, now))
      .map((row) => row.id);
  }
}
