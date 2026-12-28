import { inArray } from "drizzle-orm";
import db, { sqlite } from "../../db/client";
import { photoEvents } from "../../db/schema";
import type { PhotoAsset, PhotoChapter, PhotoTimeline } from "../../types/photos";
import { eventViews } from "./photos-event-view";
import type { PhotosEvents } from "./photos-events";
import { assetsByIds, VISIBLE } from "./photos-load";
import { decodeCursor, encodeCursor } from "./photos-records";

export const TIMELINE_PAGE = 20;
const PREVIEW = 8;
const LOOSE_KEY = "~loose";

interface Entry {
  startAt: string;
  key: string;
  loose: { endAt: string; count: number } | null;
}

export class PhotosTimeline {
  constructor(readonly events: PhotosEvents) {}

  page(userId: number, cursor?: string): PhotoTimeline {
    const before = cursor ? decodeCursor(cursor) : null;
    const events = this.eventStarts(userId, before);
    const lower = events.length === TIMELINE_PAGE ? events[events.length - 1].startAt : "";
    const loose = this.looseGroups(userId, before?.takenAt ?? "~", lower, events);
    const all = [...events, ...loose].sort(
      (a, b) =>
        b.startAt.localeCompare(a.startAt) || Number(!!b.loose) - Number(!!a.loose) || b.key.localeCompare(a.key),
    );
    const entries = all.slice(0, TIMELINE_PAGE);
    const more = events.length === TIMELINE_PAGE || all.length > TIMELINE_PAGE;
    const last = entries.at(-1);
    return {
      chapters: this.chapters(userId, entries),
      next: more && last ? encodeCursor(last.startAt, last.key) : null,
    };
  }

  private eventStarts(userId: number, before: { takenAt: string; id: string } | null): Entry[] {
    const start = before?.takenAt ?? "~";
    const key = before?.id ?? LOOSE_KEY;
    return sqlite
      .query<{ id: string; startAt: string }, [number, string, string, string, string]>(
        `SELECT e.id, e.start_at AS startAt FROM photo_events e WHERE e.user_id = ? AND e.status != 'dismissed' AND (e.start_at < ? OR (e.start_at = ? AND (? = '${LOOSE_KEY}' OR e.id < ?))) AND EXISTS (SELECT 1 FROM photo_assets a WHERE a.event_id = e.id AND ${VISIBLE}) ORDER BY e.start_at DESC, e.id DESC LIMIT ${TIMELINE_PAGE}`,
      )
      .all(userId, start, start, key, key)
      .map((row) => ({ startAt: row.startAt, key: row.id, loose: null }));
  }

  private looseGroups(userId: number, upper: string, lower: string, events: Entry[]): Entry[] {
    return sqlite
      .query<{ startAt: string; endAt: string; count: number }, [string, number, string, string]>(
        `SELECT min(a.taken_at) AS startAt, max(a.taken_at) AS endAt, count(*) AS count, substr(a.taken_at, 1, 7) AS month, (SELECT max(value) FROM json_each(?) WHERE value <= a.taken_at) AS boundary FROM photo_assets a WHERE a.user_id = ? AND a.event_id IS NULL AND ${VISIBLE} AND a.taken_at >= ? AND a.taken_at < ? GROUP BY month, boundary`,
      )
      .all(JSON.stringify(events.map((event) => event.startAt)), userId, lower, upper)
      .map((row) => ({ startAt: row.startAt, key: LOOSE_KEY, loose: { endAt: row.endAt, count: row.count } }));
  }

  private chapters(userId: number, entries: Entry[]): PhotoChapter[] {
    const eventIds = entries.flatMap((entry) => (entry.loose ? [] : [entry.key]));
    const rows = eventIds.length ? db.select().from(photoEvents).where(inArray(photoEvents.id, eventIds)).all() : [];
    const views = new Map(eventViews(userId, rows).map((view) => [view.id, view]));
    const previews = this.eventPreviews(userId, eventIds);
    return entries.flatMap((entry): PhotoChapter[] => {
      if (!entry.loose) {
        const event = views.get(entry.key);
        return event ? [{ type: "event", event, preview: previews.get(entry.key) ?? [] }] : [];
      }
      const ids = sqlite
        .query<{ id: string }, [number, string, string]>(
          `SELECT a.id FROM photo_assets a WHERE a.user_id = ? AND a.event_id IS NULL AND ${VISIBLE} AND a.taken_at BETWEEN ? AND ? ORDER BY a.taken_at DESC, a.id DESC LIMIT ${PREVIEW}`,
        )
        .all(userId, entry.startAt, entry.loose.endAt)
        .map((row) => row.id);
      return [
        {
          type: "everyday",
          startAt: entry.startAt,
          endAt: entry.loose.endAt,
          count: entry.loose.count,
          preview: assetsByIds(userId, ids),
        },
      ];
    });
  }

  private eventPreviews(userId: number, eventIds: string[]): Map<string, PhotoAsset[]> {
    const rows = sqlite
      .query<{ eventId: string; id: string }, [string]>(
        `WITH tiles AS (SELECT a.event_id AS eventId, a.id, a.favorite, a.taken_at, ntile(${PREVIEW}) OVER (PARTITION BY a.event_id ORDER BY a.taken_at, a.id) AS tile FROM photo_assets a WHERE a.event_id IN (SELECT value FROM json_each(?)) AND ${VISIBLE}), ranked AS (SELECT *, row_number() OVER (PARTITION BY eventId, tile ORDER BY favorite DESC, taken_at, id) AS n FROM tiles) SELECT eventId, id FROM ranked WHERE n = 1 ORDER BY taken_at, id`,
      )
      .all(JSON.stringify(eventIds));
    const assets = new Map(
      assetsByIds(
        userId,
        rows.map((row) => row.id),
      ).map((asset) => [asset.id, asset]),
    );
    const map = new Map<string, PhotoAsset[]>();
    for (const row of rows) {
      const asset = assets.get(row.id);
      if (asset) map.set(row.eventId, [...(map.get(row.eventId) ?? []), asset]);
    }
    return map;
  }
}
