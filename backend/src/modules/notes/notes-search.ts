import { and, eq, inArray } from "drizzle-orm";
import db, { sqlite } from "../../db/client";
import { notesItems } from "../../db/schema/notes";
import { type NotesItem, itemBody, itemTitle } from "../../shared/notes";
import type { NotesSearchHit } from "../../types/notes";
import { toNotesItem } from "./notes-records";

interface FtsRow {
  item_id: string;
  snippet: string;
}

export function buildMatchQuery(query: string): string {
  const tokens = query.match(/[\p{L}\p{N}]+/gu) ?? [];
  return tokens
    .slice(0, 12)
    .map((token) => `"${token}"*`)
    .join(" ");
}

export class NotesSearch {
  index(userId: number, item: NotesItem): void {
    this.remove(item.id);
    if (item.deletedAt !== null) return;
    sqlite
      .query("INSERT INTO notes_fts (item_id, user_id, title, body) VALUES (?, ?, ?, ?)")
      .run(item.id, userId, itemTitle(item), itemBody(item));
  }

  remove(itemId: string): void {
    sqlite.query("DELETE FROM notes_fts WHERE item_id = ?").run(itemId);
  }

  search(userId: number, query: string, limit: number): NotesSearchHit[] {
    const match = buildMatchQuery(query);
    if (!match) return [];
    const rows = sqlite
      .query(
        `SELECT item_id, snippet(notes_fts, -1, '<mark>', '</mark>', '…', 12) AS snippet
         FROM notes_fts WHERE notes_fts MATCH ? AND user_id = ? ORDER BY bm25(notes_fts) LIMIT ?`,
      )
      .all(match, userId, Math.max(1, Math.min(limit, 200))) as FtsRow[];
    if (rows.length === 0) return [];
    const found = db
      .select()
      .from(notesItems)
      .where(
        and(
          eq(notesItems.userId, userId),
          inArray(
            notesItems.id,
            rows.map((row) => row.item_id),
          ),
        ),
      )
      .all();
    const byId = new Map(found.map((row) => [row.id, row]));
    const hits: NotesSearchHit[] = [];
    for (const row of rows) {
      const record = byId.get(row.item_id);
      if (record && record.deletedAt === null) hits.push({ item: toNotesItem(record), snippet: row.snippet });
    }
    return hits;
  }
}
