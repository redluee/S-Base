import { and, eq, inArray, isNull, or, gt } from "drizzle-orm";
import db, { sqlite } from "../../db/client";
import { type photoEvents, photoShares } from "../../db/schema";
import type { PhotoEvent, PhotoPersonRef } from "../../types/photos";
import { assetsByIds, VISIBLE } from "./photos-load";
import { nowIso } from "./photos-records";

export type EventRow = typeof photoEvents.$inferSelect;

const IN_EVENTS = "a.event_id IN (SELECT value FROM json_each(?))";
const PEOPLE_LIMIT = 8;

function grouped<T extends { eventId: string }>(rows: T[]): Map<string, T[]> {
  const map = new Map<string, T[]>();
  for (const row of rows) {
    const list = map.get(row.eventId);
    if (list) list.push(row);
    else map.set(row.eventId, [row]);
  }
  return map;
}

export function eventViews(userId: number, rows: EventRow[]): PhotoEvent[] {
  if (rows.length === 0) return [];
  const ids = JSON.stringify(rows.map((row) => row.id));
  const counts = new Map(
    sqlite
      .query<{ eventId: string; n: number }, [string]>(
        `SELECT a.event_id AS eventId, count(*) AS n FROM photo_assets a WHERE ${IN_EVENTS} AND ${VISIBLE} GROUP BY a.event_id`,
      )
      .all(ids)
      .map((row) => [row.eventId, row.n]),
  );
  const covers = sqlite
    .query<{ eventId: string; id: string }, [string]>(
      `SELECT eventId, id FROM (SELECT a.event_id AS eventId, a.id, row_number() OVER (PARTITION BY a.event_id ORDER BY a.id = e.cover_id DESC, a.favorite DESC, a.taken_at, a.id) AS n FROM photo_assets a JOIN photo_events e ON e.id = a.event_id WHERE ${IN_EVENTS} AND ${VISIBLE}) WHERE n = 1`,
    )
    .all(ids);
  const coverAssets = new Map(
    assetsByIds(
      userId,
      covers.map((cover) => cover.id),
    ).map((asset) => [asset.id, asset]),
  );
  const coverOf = new Map(covers.map((cover) => [cover.eventId, coverAssets.get(cover.id) ?? null]));
  const places = grouped(
    sqlite
      .query<{ eventId: string; name: string }, [string]>(
        `SELECT a.event_id AS eventId, p.name FROM photo_assets a JOIN photo_places p ON p.id = a.place_id WHERE ${IN_EVENTS} AND ${VISIBLE} GROUP BY a.event_id, p.name ORDER BY min(a.taken_at)`,
      )
      .all(ids),
  );
  const people = grouped(
    sqlite
      .query<PhotoPersonRef & { eventId: string }, [string]>(
        `SELECT a.event_id AS eventId, p.id, p.name, coalesce(p.cover_face_id, min(f.id)) AS faceId FROM photo_assets a JOIN photo_faces f ON f.asset_id = a.id JOIN photo_people p ON p.id = f.person_id WHERE ${IN_EVENTS} AND ${VISIBLE} AND p.hidden = 0 AND p.name IS NOT NULL GROUP BY a.event_id, p.id ORDER BY count(*) DESC`,
      )
      .all(ids),
  );
  const shared = new Set(
    db
      .select({ eventId: photoShares.eventId })
      .from(photoShares)
      .where(
        and(
          inArray(
            photoShares.eventId,
            rows.map((row) => row.id),
          ),
          eq(photoShares.userId, userId),
          isNull(photoShares.revokedAt),
          or(isNull(photoShares.expiresAt), gt(photoShares.expiresAt, nowIso())),
        ),
      )
      .all()
      .map((share) => share.eventId),
  );
  return rows.map((row) => ({
    id: row.id,
    title: row.title,
    status: row.status,
    startAt: row.startAt,
    endAt: row.endAt,
    count: counts.get(row.id) ?? 0,
    cover: coverOf.get(row.id) ?? null,
    places: (places.get(row.id) ?? []).map((place) => place.name),
    people: (people.get(row.id) ?? []).slice(0, PEOPLE_LIMIT).map(({ id, name, faceId }) => ({ id, name, faceId })),
    shared: shared.has(row.id),
  }));
}
